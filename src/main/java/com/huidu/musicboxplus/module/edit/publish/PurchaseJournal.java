package com.huidu.musicboxplus.module.edit.publish;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoublePredicate;

/** Stores the last confirmed phase around each economy call. An in-progress call requires reconciliation. */
public final class PurchaseJournal {

    public static final String DIRECTORY = "purchase-journal";
    private static final int PAGE_SIZE = 8;
    private static final String SUFFIX = ".properties";
    // A module reload can replace the manager while a queued refund still references the old one.
    private static final Set<UUID> REFUNDS_IN_PROGRESS = ConcurrentHashMap.newKeySet();

    public enum Phase {
        DEBIT_PENDING, DECLINED, PAID, REFUND_PENDING, REFUND_DUE, REFUNDED, DELIVERED, ACCOUNTING_PENDING, REVENUE_RECORDED, COMPLETE
    }

    public record Transaction(UUID id, UUID listing, UUID buyer, UUID author, double amount,
                              double authorRevenue, UUID copy, Phase phase) {
        public Transaction withPhase(Phase next) {
            return new Transaction(id, listing, buyer, author, amount, authorRevenue, copy, next);
        }

        public Transaction withCopy(UUID copyId) {
            return new Transaction(id, listing, buyer, author, amount, authorRevenue, copyId, phase);
        }
    }

    /** A null transaction denotes an unreadable receipt. Its id is still useful for reconciliation. */
    public record ReviewEntry(UUID id, Transaction transaction) {}

    public record ReviewPage(int page, int pages, int count, List<ReviewEntry> entries) {}

    private final Path directory;

    public PurchaseJournal(Path directory) {
        this.directory = directory;
    }

    void write(Transaction transaction) throws IOException {
        Files.createDirectories(directory);
        Properties fields = new Properties();
        fields.setProperty("listing", transaction.listing().toString());
        fields.setProperty("buyer", transaction.buyer().toString());
        fields.setProperty("author", transaction.author().toString());
        fields.setProperty("amount", Double.toString(transaction.amount()));
        fields.setProperty("authorRevenue", Double.toString(transaction.authorRevenue()));
        fields.setProperty("phase", transaction.phase().name());
        if (transaction.copy() != null) {
            fields.setProperty("copy", transaction.copy().toString());
        }

        Path temp = Files.createTempFile(directory, transaction.id() + "-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temp)) {
                fields.store(output, null);
            }
            Files.move(temp, file(transaction.id()), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Transaction read(UUID id) throws IOException {
        Properties fields = new Properties();
        try (var input = Files.newInputStream(file(id))) {
            fields.load(input);
            String copy = fields.getProperty("copy");
            double amount = Double.parseDouble(fields.getProperty("amount"));
            double revenue = Double.parseDouble(fields.getProperty("authorRevenue"));
            if (!Double.isFinite(amount) || amount < 0 || !Double.isFinite(revenue)
                    || revenue < 0 || revenue > amount) {
                throw new IllegalArgumentException("Invalid transaction amount");
            }
            return new Transaction(id, UUID.fromString(fields.getProperty("listing")),
                    UUID.fromString(fields.getProperty("buyer")), UUID.fromString(fields.getProperty("author")),
                    amount, revenue, copy == null ? null : UUID.fromString(copy),
                    Phase.valueOf(fields.getProperty("phase")));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IOException("Invalid purchase record " + id, e);
        }
    }

    /** Read on an I/O worker. Only retain unsettled receipts, and never hold up an active payment. */
    ReviewPage listOpen(int requestedPage) throws IOException {
        if (requestedPage < 1) {
            throw new IllegalArgumentException("Invalid page");
        }
        List<ReviewEntry> open = new ArrayList<>();
        if (!Files.notExists(directory)) {
            try (var files = Files.newDirectoryStream(directory, "*" + SUFFIX)) {
                for (Path path : files) {
                    String name = path.getFileName().toString();
                    UUID id;
                    try {
                        id = UUID.fromString(name.substring(0, name.length() - SUFFIX.length()));
                    } catch (IllegalArgumentException ignored) {
                        continue;
                    }
                    if (!name.equals(id + SUFFIX)) {
                        continue;
                    }
                    try {
                        Transaction transaction = read(id);
                        switch (transaction.phase()) {
                            case DECLINED, REFUNDED, COMPLETE -> { }
                            default -> open.add(new ReviewEntry(id, transaction));
                        }
                    } catch (IOException unreadable) {
                        open.add(new ReviewEntry(id, null));
                    }
                }
            } catch (DirectoryIteratorException failure) {
                throw failure.getCause();
            }
        }
        open.sort(Comparator.comparing(ReviewEntry::id));
        int pages = Math.max(1, Math.ceilDiv(open.size(), PAGE_SIZE));
        int page = Math.min(requestedPage, pages);
        int start = (page - 1) * PAGE_SIZE;
        int end = start + Math.min(PAGE_SIZE, open.size() - start);
        return new ReviewPage(page, pages, open.size(), List.copyOf(open.subList(start, end)));
    }

    // Re-read after asynchronous copy cleanup. A pending deposit could already have succeeded,
    // so an exception or an interrupted final write must leave REFUND_PENDING for manual review.
    boolean refund(Transaction expected, UUID buyer, DoublePredicate deposit) throws IOException {
        if (!expected.buyer().equals(buyer)
                || (expected.phase() != Phase.PAID && expected.phase() != Phase.REFUND_DUE)
                || !REFUNDS_IN_PROGRESS.add(expected.id())) {
            return false;
        }
        try {
            if (!expected.equals(read(expected.id()))) {
                return false;
            }
            if (expected.amount() == 0) {
                write(expected.withPhase(Phase.REFUNDED));
                return true;
            }
            write(expected.withPhase(Phase.REFUND_PENDING));
            boolean refunded = deposit.test(expected.amount());
            write(expected.withPhase(refunded ? Phase.REFUNDED : Phase.REFUND_DUE));
            return refunded;
        } finally {
            REFUNDS_IN_PROGRESS.remove(expected.id());
        }
    }

    private Path file(UUID id) {
        return directory.resolve(id + SUFFIX);
    }
}
