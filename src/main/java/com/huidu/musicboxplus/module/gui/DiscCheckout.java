package com.huidu.musicboxplus.module.gui;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/** One catalog purchase. Only the confirmed prefix of the order is charged. */
final class DiscCheckout {
    private DiscCheckout() {}

    enum Phase {
        DEBIT_PENDING, DECLINED, DEBIT_UNCERTAIN, DELIVERING,
        REFUND_PENDING, REFUND_DUE, REFUND_UNCERTAIN, COMPLETE
    }

    record Result(Phase phase, int delivered, double total, double refund, RuntimeException failure) {}

    static double amount(double unitPrice, int count) {
        if (!Double.isFinite(unitPrice) || unitPrice < 0 || count < 0) {
            throw new IllegalArgumentException("Invalid disc price or count");
        }
        double total = BigDecimal.valueOf(unitPrice).multiply(BigDecimal.valueOf(count)).doubleValue();
        if (!Double.isFinite(total)) {
            throw new IllegalArgumentException("Disc total out of range");
        }
        return total;
    }

    static <S, T> Result purchase(List<S> songs, double unitPrice,
                                  Function<S, T> build, DoublePredicate debit,
                                  Predicate<T> deliver, DoublePredicate refund, Predicate<Result> journal) {
        if (songs.isEmpty()) {
            throw new IllegalArgumentException("Empty disc order");
        }
        double total = amount(unitPrice, songs.size());
        // A broken item model must abort the entire order before any money moves.
        List<T> discs = songs.stream().map(song -> Objects.requireNonNull(build.apply(song), "Missing disc")).toList();
        if (total > 0) {
            if (!journal.test(new Result(Phase.DEBIT_PENDING, 0, total, 0, null))) {
                return new Result(Phase.DECLINED, 0, total, 0, null);
            }
            boolean accepted;
            try {
                accepted = debit.test(total);
            } catch (RuntimeException failure) {
                return record(journal, new Result(Phase.DEBIT_UNCERTAIN, 0, total, 0, failure));
            }
            if (!accepted) {
                return record(journal, new Result(Phase.DECLINED, 0, total, 0, null));
            }
            journal.test(new Result(Phase.DELIVERING, 0, total, 0, null));
        }

        int delivered = 0;
        RuntimeException deliveryError = null;
        try {
            for (T disc : discs) {
                if (!deliver.test(disc)) break;
                delivered++;
            }
        } catch (RuntimeException failure) {
            deliveryError = failure;
        }

        double remainder = amount(unitPrice, discs.size() - delivered);
        if (total == 0) {
            return new Result(Phase.COMPLETE, delivered, 0, 0, deliveryError);
        }
        if (remainder > 0) {
            journal.test(new Result(Phase.REFUND_PENDING, delivered, total, remainder, deliveryError));
            boolean refunded;
            try {
                refunded = refund.test(remainder);
            } catch (RuntimeException failure) {
                // A provider may throw after moving money. Do not issue another deposit.
                return record(journal, new Result(Phase.REFUND_UNCERTAIN, delivered, total, remainder, failure));
            }
            if (!refunded) {
                return record(journal, new Result(Phase.REFUND_DUE, delivered, total, remainder, deliveryError));
            }
        }
        return record(journal, new Result(Phase.COMPLETE, delivered, total, remainder, deliveryError));
    }

    private static Result record(Predicate<Result> journal, Result result) {
        journal.test(result);
        return result;
    }
}
