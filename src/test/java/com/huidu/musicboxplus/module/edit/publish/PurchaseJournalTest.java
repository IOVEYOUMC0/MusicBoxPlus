package com.huidu.musicboxplus.module.edit.publish;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Phase;
import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Transaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

class PurchaseJournalTest {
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
