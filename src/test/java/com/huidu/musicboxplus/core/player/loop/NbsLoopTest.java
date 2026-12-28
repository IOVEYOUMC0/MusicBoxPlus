package com.huidu.musicboxplus.core.player.loop;

import com.huidu.musicboxplus.MusicBoxConfig;
import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.engine.PlaybackCursor;
import com.huidu.musicboxplus.core.nbs.NbsReader;
import com.huidu.musicboxplus.core.nbs.NbsWriter;
import com.huidu.musicboxplus.core.nbs.RawNbsCustomInstrument;
import com.huidu.musicboxplus.core.nbs.RawNbsNote;
import com.huidu.musicboxplus.core.nbs.RawNbsSong;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.List;

import static com.huidu.musicboxplus.core.player.loop.SongEndAction.*;
import static org.junit.jupiter.api.Assertions.*;

class NbsLoopTest {
    private static RawNbsSong track(boolean enabled, int start, int count) {
        return new RawNbsSong(4, 16, 10, 1, "Loop", "", "", "", 1000, 4, enabled, count, start,
                List.of(new RawNbsNote(3, 0, 16, 45, 0, 100, 300),
                        new RawNbsNote(4, 0, 0, 45, 100, 100, 0)),
                List.of(), List.of(new RawNbsCustomInstrument("Tempo Changer", "", 45, false)));
    }

    @Test
    void seekReplaysTheMarkedTickAtItsOwnTempoWithoutTheIntro() throws IOException {
        var output = new ByteArrayOutputStream();
        NbsWriter.write(track(true, 4, 2), output);
        var song = CompiledSong.compile(NbsReader.read(output.toByteArray()));
        assertEquals(new CompiledSong.Loop(4, 2), song.loop());
        for (float speed : new float[] {0.5f, 1f, 2f}) {
            var cursor = new PlaybackCursor(song);
            cursor.setSpeed(speed);
            cursor.setPlaying(true);
            for (int completed = 0; completed < 2; completed++) {
                while (!cursor.finished()) {
                    assertEquals(1, cursor.advance(cursor.nanosUntilNextTick()));
                }
                assertEquals(REPLAY_NBS, decide(LoopMode.OFF, true, true, false, song.loop(), completed));
                cursor.seek(song.loop().startTick());
                long period = (long) (50_000_000 / (double) speed);
                assertEquals(period, cursor.nanosUntilNextTick());
                assertEquals(1, cursor.advance(period));
                assertEquals(4, cursor.firstEmittedTick());
            }
            assertEquals(ADVANCE_NEXT, decide(LoopMode.OFF, true, true, false, song.loop(), 2));
        }
    }

    @Test
    void exhaustedLoopsUseTheExistingStopWrapAndHoldPolicies() {
        var loop = CompiledSong.compile(track(true, 0, 1)).loop();
        assertEquals(REPLAY_NBS, decide(LoopMode.OFF, false, true, false, loop, 0));
        assertEquals(STOP, decide(LoopMode.OFF, false, true, false, loop, 1));
        assertEquals(HOLD_AT_END, decide(LoopMode.OFF, false, true, true, loop, 1));
        assertEquals(RESTART_FIRST, decide(LoopMode.ALL, false, true, true, loop, 1));
        // A second listener can still use the same compiled arrangement from the start.
        assertEquals(REPLAY_NBS, decide(LoopMode.OFF, false, true, false, loop, 0));
    }

    @Test
    void unlimitedLoopYieldsToQueuedSongsAndExplicitModes() {
        var loop = CompiledSong.compile(track(true, 4, 0)).loop();
        assertEquals(REPLAY_NBS, decide(LoopMode.OFF, false, true, false, loop, 0));
        assertEquals(ADVANCE_NEXT, decide(LoopMode.OFF, true, true, false, loop, 0));
        assertEquals(RESTART_FIRST, decide(LoopMode.ALL, false, true, false, loop, 0));
        assertEquals(REPLAY_CURRENT, decide(LoopMode.SINGLE, true, true, false, loop, 0));
        assertEquals(STOP, decide(LoopMode.OFF, false, false, false, loop, 0));
    }

    @Test
    void existingServersMustOptInToFileLoops() {
        assertFalse(MusicBoxConfig.createDefault().isNbsLoopEnabled());
        assertFalse(MusicBoxConfig.parseConfig(new ByteArrayInputStream(
                "playDelayTicks: 0".getBytes(StandardCharsets.UTF_8))).isNbsLoopEnabled());
        assertTrue(MusicBoxConfig.parseConfig(new ByteArrayInputStream(
                "nbsLoopEnabled: true".getBytes(StandardCharsets.UTF_8))).isNbsLoopEnabled());
    }

    @Test
    void disabledOrInvalidMarkersFallBackToNormalPlayback() {
        for (var raw : List.of(track(false, 4, 1), track(true, -1, 1), track(true, 10, 1),
                track(true, 11, 0), track(true, 0, -1), track(true, 0, 256))) {
            assertNull(CompiledSong.compile(raw).loop());
        }
        assertEquals(STOP, decide(LoopMode.OFF, false, true, false, null, 0));
    }
}
