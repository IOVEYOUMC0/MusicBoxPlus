package com.huidu.musicboxplus.module.edit.publish;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.UUID;

/** Stores the last confirmed phase around each economy call. An in-progress call requires reconciliation. */
public final class PurchaseJournal {

    public static final String DIRECTORY = "purchase-journal";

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
        }
        try {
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

    private Path file(UUID id) {
        return directory.resolve(id + ".properties");
    }
}
