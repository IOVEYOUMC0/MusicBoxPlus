package com.huidu.musicboxplus.core.player.models;

import com.huidu.musicboxplus.core.player.models.MusicBoxSongPlayerModel.Position;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaybackPositionTest {
    @Test
    void keepsProgressAndLoopCountOnlyWhenTheLoadedSongStillOwnsTheCursor() {
        assertEquals(new Position(780, 2), Position.capture(false, true, 780, 2));
        // A click moved the selection before the new arrangement has been compiled.
        assertEquals(new Position(-1, 0), Position.capture(false, false, 780, 2));
        // Transitioning to another occurrence of the same song must also start over.
        assertEquals(new Position(-1, 0), Position.capture(true, true, 780, 2));
    }
}
