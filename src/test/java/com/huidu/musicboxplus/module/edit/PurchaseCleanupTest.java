package com.huidu.musicboxplus.module.edit;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PurchaseCleanupTest {
    @Test
    void deletesCommittedCopyAfterCacheWithdrawalAndAllowsRefundRetry() {
        Map<UUID, UUID> store = new HashMap<>();
        var manager = new PlayerMusicManager(music -> {
            store.put(music.getUniqueId(), music.getAuthorUUID());
            return true;
        }, store::remove);
        UUID id = UUID.randomUUID();
        var copy = new PlayerMusic(id, "copy", "buyer", UUID.randomUUID(),
                PlayerMusic.TimeSignature.FOUR_FOUR, 120, 4, 1, 1, List.of(), "");
        assertTrue(manager.saveMusicSync(copy));
        manager.discardUnsavedMusic(id);
        assertNull(manager.getMusicById(id));
        assertTrue(store.containsKey(id));
        assertTrue(manager.deleteMusic(id));
        assertFalse(store.containsKey(id));
        assertTrue(manager.deleteMusic(id));
    }
}
