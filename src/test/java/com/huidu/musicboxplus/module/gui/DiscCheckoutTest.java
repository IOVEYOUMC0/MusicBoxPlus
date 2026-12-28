package com.huidu.musicboxplus.module.gui;

import com.huidu.musicboxplus.module.gui.DiscCheckout.Phase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class DiscCheckoutTest {
    private final List<Integer> songs = List.of(7, 11, 42);
    private final List<Double> debits = new ArrayList<>();
    private final List<Double> refunds = new ArrayList<>();
    private final List<Integer> delivered = new ArrayList<>();
    private final List<DiscCheckout.Result> journal = new ArrayList<>();

    @Test
    void missingItemAbortsBeforeAnyPaymentOrDelivery() {
        assertThrows(NullPointerException.class, () -> DiscCheckout.purchase(songs, 2,
                song -> song == 42 ? null : song, debits::add, delivered::add, refunds::add, journal::add));
        assertTrue(debits.isEmpty() && delivered.isEmpty() && journal.isEmpty() && refunds.isEmpty());
    }

    @Test
    void unrecordableOrDeclinedDebitsDoNotDeliver() {
        var unrecordable = DiscCheckout.purchase(songs, 1, n -> n, debits::add, delivered::add, refunds::add, r -> false);
        assertEquals(Phase.DECLINED, unrecordable.phase());
        assertTrue(debits.isEmpty());
        var declined = DiscCheckout.purchase(songs, 1, n -> n, amount -> false, delivered::add, refunds::add, journal::add);
        assertEquals(Phase.DECLINED, declined.phase());
        assertTrue(delivered.isEmpty() && refunds.isEmpty());
    }

    @Test
    void partialDeliveryRefundsOnlyTheUndeliveredSuffix() {
        var result = DiscCheckout.purchase(songs, 0.1, n -> n, debits::add,
                n -> n != 11 && delivered.add(n), refunds::add, journal::add);
        assertEquals(List.of(0.3), debits);
        assertEquals(List.of(0.2), refunds);
        assertEquals(List.of(7), delivered);
        assertEquals(1, result.delivered());
        assertEquals(List.of(Phase.DEBIT_PENDING, Phase.DELIVERING, Phase.REFUND_PENDING, Phase.COMPLETE),
                journal.stream().map(DiscCheckout.Result::phase).toList());
    }

    @Test
    void thrownDeliveryRefundsRemainingDiscsOnce() {
        var result = DiscCheckout.purchase(songs, 2.015, n -> n, debits::add, n -> {
            if (n == 42) throw new IllegalStateException("inventory unavailable");
            return delivered.add(n);
        }, refunds::add, journal::add);
        assertEquals(Phase.COMPLETE, result.phase());
        assertEquals(List.of(6.045), debits);
        assertEquals(List.of(2.015), refunds);
        assertEquals(List.of(7, 11), delivered);
        assertNotNull(result.failure());
    }

    @Test
    void fullInventorySingleDiscRecordsRefusedRefundForReview(@TempDir Path path) throws Exception {
        var receipt = new DiscReceipt(path, UUID.randomUUID(), UUID.randomUUID(), List.of(7), Logger.getAnonymousLogger());
        var result = DiscCheckout.purchase(receipt.songs(), 50, n -> n, debits::add,
                n -> false, amount -> false, receipt::append);
        assertEquals(Phase.REFUND_DUE, result.phase());
        String line = Files.readAllLines(path.resolve(receipt.id() + ".log")).getLast();
        assertTrue(line.contains("REFUND_DUE buyer=" + receipt.buyer()));
        assertTrue(line.contains("refund=50.0 delivered=0 orderedSongIds=[7]"));
    }

    @Test
    void providerThrowingAfterDebitDoesNotDeliverOrAssumeARefundIsDue() {
        var result = DiscCheckout.purchase(songs, 1, n -> n, amount -> {
            debits.add(amount);
            throw new IllegalStateException("unknown debit");
        }, delivered::add, refunds::add, journal::add);
        assertEquals(Phase.DEBIT_UNCERTAIN, result.phase());
        assertEquals(List.of(3.0), debits);
        assertTrue(delivered.isEmpty() && refunds.isEmpty());
    }

    @Test
    void providerThrowingAfterDepositNeverRepeatsIt() {
        var result = DiscCheckout.purchase(songs, 1, n -> n, debits::add, n -> false, amount -> {
            refunds.add(amount);
            throw new IllegalStateException("unknown deposit");
        }, journal::add);
        assertEquals(Phase.REFUND_UNCERTAIN, result.phase());
        assertEquals(List.of(3.0), refunds);
        assertEquals(result, journal.getLast());
    }

    @Test
    void freeOrdersBypassTheEconomyAndJournal() {
        var result = DiscCheckout.purchase(songs, 0, n -> n, debits::add, delivered::add, refunds::add, journal::add);
        assertEquals(Phase.COMPLETE, result.phase());
        assertEquals(songs, delivered);
        assertTrue(debits.isEmpty() && refunds.isEmpty() && journal.isEmpty());
    }
}
