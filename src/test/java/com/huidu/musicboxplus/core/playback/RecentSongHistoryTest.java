package com.huidu.musicboxplus.core.playback;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RecentSongHistoryTest {
    @Test
    void earlyLogoutRetainsOlderPlaysWithoutDuplicatesOrOverflow() {
        assertEquals(List.of(3, 1, 2), RecentSongHistory.mergeNewestFirst(List.of(3, 1), List.of(1, 2, 4), 3));
        assertEquals(List.of(3), RecentSongHistory.mergeNewestFirst(List.of(3), List.of(2, 1), 1));
    }
}
