package com.huidu.musicboxplus.module.lifecycle;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReloadPlaybackStateTest {
    @Test
    void removedSongsCannotTransferPlaybackPositionToAnotherSong() {
        var before = List.of(1, 2, 3);
        assertEquals(0, ReloadPlaybackState.chooseRestoredPlaylistIndex(before, 1, List.of(2, 3)));
        assertEquals(1, ReloadPlaybackState.chooseRestoredPlaylistIndex(before, 1, List.of(1, 3)));
        assertEquals(0, ReloadPlaybackState.restoredTick(2, 3, 420));
        assertEquals(421, ReloadPlaybackState.restoredTick(2, 2, 420));
    }
}
