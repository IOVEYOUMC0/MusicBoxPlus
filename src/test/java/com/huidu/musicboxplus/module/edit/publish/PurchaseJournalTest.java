package com.huidu.musicboxplus.module.edit.publish;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Phase;
import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Transaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

class PurchaseJournalTest {
    private static Transaction purchase(long n, Phase phase) {
        return new Transaction(new UUID(0, n), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                23.5, 20, UUID.randomUUID(), phase);
    }

    @Test
    void listsOnlyUnsettledReceiptsWithStablePagesAndReportsCorruption(@TempDir Path root) throws Exception {
        Path directory = root.resolve(PurchaseJournal.DIRECTORY);
        PurchaseJournal journal = new PurchaseJournal(directory);
        assertEquals(0, journal.listOpen(1).count());
        assertFalse(Files.exists(directory));
        for (Phase phase : Phase.values()) {
            journal.write(purchase(phase.ordinal(), phase));
        }
        var due = purchase(98, Phase.REFUND_DUE);
        journal.write(due);
        UUID unreadable = new UUID(0, 99);
        Files.writeString(directory.resolve(unreadable + ".properties"), "phase=\\uZZZZ");
        Files.writeString(directory.resolve("other.properties"), "");
        Files.writeString(directory.resolve(UUID.randomUUID() + ".tmp"), "");
        assertThrows(IOException.class, () -> journal.read(unreadable));

        var first = journal.listOpen(1);
        assertEquals(9, first.count());
        assertEquals(2, first.pages());
        assertEquals(List.of(Phase.DEBIT_PENDING, Phase.PAID, Phase.REFUND_PENDING, Phase.REFUND_DUE,
                        Phase.DELIVERED, Phase.ACCOUNTING_PENDING, Phase.REVENUE_RECORDED, Phase.REFUND_DUE),
                first.entries().stream().map(entry -> entry.transaction().phase()).toList());
        var last = journal.listOpen(Integer.MAX_VALUE);
        assertEquals(2, last.page());
        assertEquals(1, last.entries().size());
        assertEquals(unreadable, last.entries().getFirst().id());
        assertNull(last.entries().getFirst().transaction());
        assertThrows(IllegalArgumentException.class, () -> journal.listOpen(0));
    }

    @Test
    void retriesDeclinedRefundOnceAndRejectsStaleReceipts(@TempDir Path root) throws Exception {
        var paid = purchase(1, Phase.PAID);
        PurchaseJournal journal = new PurchaseJournal(root);
        journal.write(paid);
        assertFalse(journal.refund(paid, paid.buyer(), amount -> false));
        var due = paid.withPhase(Phase.REFUND_DUE);
        assertEquals(due, journal.read(paid.id()));
        assertFalse(journal.refund(due, UUID.randomUUID(), amount -> fail()));
        assertFalse(journal.refund(due.withCopy(UUID.randomUUID()), due.buyer(), amount -> fail()));
        assertFalse(journal.refund(paid, paid.buyer(), amount -> fail()));
        AtomicInteger deposits = new AtomicInteger();
        assertTrue(journal.refund(due, due.buyer(), amount -> {
            assertEquals(due.amount(), amount);
            deposits.incrementAndGet();
            return true;
        }));
        assertFalse(new PurchaseJournal(root).refund(due, due.buyer(), amount -> fail()));
        assertEquals(1, deposits.get());
        assertEquals(Phase.REFUNDED, journal.read(due.id()).phase());
        assertEquals(0, journal.listOpen(1).count());
    }

    @Test
    void competingRefundsAcrossManagersPayOnce(@TempDir Path root) throws Exception {
        var due = purchase(3, Phase.REFUND_DUE);
        new PurchaseJournal(root).write(due);
        var start = new CountDownLatch(1);
        var deposits = new AtomicInteger();
        var results = new ArrayList<Future<Boolean>>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 8; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return new PurchaseJournal(root).refund(due, due.buyer(), amount -> {
                        deposits.incrementAndGet();
                        return true;
                    });
                }));
            }
            start.countDown();
            int successes = 0;
            for (var result : results) {
                if (result.get()) successes++;
            }
            assertEquals(1, successes);
        }
        assertEquals(1, deposits.get());
        assertEquals(Phase.REFUNDED, new PurchaseJournal(root).read(due.id()).phase());
    }

    @Test
    void interruptedDepositRemainsPendingAcrossRestart(@TempDir Path root) throws Exception {
        PurchaseJournal journal = new PurchaseJournal(root);
        var due = purchase(1, Phase.REFUND_DUE);
        journal.write(due);
        assertThrows(IllegalStateException.class, () -> journal.refund(due, due.buyer(), amount -> {
            throw new IllegalStateException("Unknown provider outcome");
        }));
        PurchaseJournal reopened = new PurchaseJournal(root);
        var pending = reopened.read(due.id());
        assertEquals(Phase.REFUND_PENDING, pending.phase());
        assertFalse(reopened.refund(due, due.buyer(), amount -> fail()));
        assertFalse(reopened.refund(pending, pending.buyer(), amount -> fail()));
        var uncertainDebit = purchase(2, Phase.DEBIT_PENDING);
        reopened.write(uncertainDebit);
        assertFalse(reopened.refund(uncertainDebit, uncertainDebit.buyer(), amount -> fail()));
    }

    @Test
    void preservesInterruptedAndDeclinedRefundsAcrossReopen(@TempDir Path root) throws Exception {
        UUID id = UUID.randomUUID();
        var paid = new Transaction(id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                23.5, 20, UUID.randomUUID(), Phase.PAID);
        var beforeRefund = paid.withPhase(Phase.REFUND_PENDING);
        new PurchaseJournal(root).write(beforeRefund);
        assertEquals(beforeRefund, new PurchaseJournal(root).read(id));
        var declined = paid.withPhase(Phase.REFUND_DUE);
        new PurchaseJournal(root).write(declined);
        assertEquals(declined, new PurchaseJournal(root).read(id));
        var refunded = declined.withPhase(Phase.REFUNDED);
        new PurchaseJournal(root).write(refunded);
        assertEquals(refunded, new PurchaseJournal(root).read(id));
    }
}
