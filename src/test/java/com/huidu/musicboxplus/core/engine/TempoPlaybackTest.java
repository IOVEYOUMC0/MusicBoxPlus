package com.huidu.musicboxplus.core.engine;

import com.huidu.musicboxplus.core.nbs.RawNbsCustomInstrument;
import com.huidu.musicboxplus.core.nbs.RawNbsNote;
import com.huidu.musicboxplus.core.nbs.RawNbsSong;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TempoPlaybackTest {
    private static RawNbsNote marker(int tick, int pitch) {
        return new RawNbsNote(tick, 0, 16, 45, 0, 100, pitch);
    }

    private static CompiledSong compile(String name, RawNbsNote... notes) {
        return CompiledSong.compile(new RawNbsSong(5, 16, 4000, 1, "Test", "", "", "", 1000, 4,
                false, 0, 0, List.of(notes), List.of(), List.of(new RawNbsCustomInstrument(name, "", 45, false))));
    }

    @Test
    void preservesTheTimeOfTheFastPassageAndItsSeekPoints() {
        var song = compile("Tempo Changer", marker(0, 408), marker(3480, 1224), marker(3576, 408));
        var timing = song.timing();
        assertEquals(96 / 81.6, timing.secondsAt(3576) - timing.secondsAt(3480), 0.00001);
        assertEquals(3510, timing.tickAtProgress(timing.progressAt(3510)));
        var cursor = new PlaybackCursor(song);
        cursor.setPlaying(true);
        cursor.seek(3480);
        cursor.advance(1_176_471_000L);
        assertEquals(3575, cursor.tick());
        assertEquals(27.2f, song.ticksPerSecondAt(3576));
    }

    @Test
    void crossesTempoBoundariesInOneWakeAndKeepsFractionOnSpeedChange() {
        var song = compile("Tempo Changer", marker(2, 300), marker(5, 150));
        var cursor = new PlaybackCursor(song);
        cursor.setPlaying(true);
        assertEquals(5, cursor.advance(400_000_000));
        assertEquals(4, cursor.tick());
        cursor.setSpeed(2);
        assertEquals(25_000_000, cursor.nanosUntilNextTick());
        assertEquals(1, cursor.advance(25_000_000));
        assertEquals(5, cursor.firstEmittedTick());
    }

    @Test
    void blankInstrumentsAndInvalidMarkersDoNotChangeTempo() {
        assertEquals(10f, compile("Unused", marker(0, 750)).ticksPerSecondAt(1));
        assertEquals(10f, compile("Tempo Changer", marker(0, -10), marker(1, 0)).ticksPerSecondAt(1));
    }
}
