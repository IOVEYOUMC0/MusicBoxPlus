package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.api.player.PlayerSongPlayer;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.engine.PlaybackCursor;
import com.huidu.musicboxplus.core.nbs.RawNbsNote;
import com.huidu.musicboxplus.core.nbs.RawNbsSong;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ShopPreviewTest {
    private static final long MS = 1_000_000L;
    private static final long START = 123_456_789L;

    private static ShopPreview.Sample sample(int lastTick) {
        var note = new RawNbsNote(lastTick, 0, 0, 45, 100, 100, 0);
        var song = CompiledSong.compile(new RawNbsSong(4, 16, lastTick, 1, "", "", "", "",
                1000, 4, true, 0, 0, List.of(note), List.of(), List.of()));
        return new ShopPreview.Sample(song, START);
    }

    @Test
    void hardDeadlineSkipsOverdueTicksEvenAfterALongStall() {
        var sample = sample(500);
        assertEquals(1, sample.advance(START + 100 * MS));
        assertEquals(PlaybackCursor.MAX_CATCH_UP_TICKS, sample.advance(START + 14_900 * MS));
        assertFalse(sample.finished());
        assertEquals(0, sample.advance(START + 15_000 * MS));
        assertTrue(sample.finished());
        assertEquals(0, sample.advance(START + 25_000 * MS));
        assertEquals(0, sample(500).advance(START + 20_000 * MS));
    }

    @Test
    void shortSampleFinishesAfterItsLastTickEvenIfTheSongLoops() {
        var sample = sample(1);
        assertEquals(0, sample.advance(START + 50 * MS));
        assertEquals(1, sample.advance(START + 100 * MS));
        assertFalse(sample.finished());
        assertEquals(1, sample.advance(START + 200 * MS));
        assertTrue(sample.finished());
        assertEquals(0, sample.advance(START + 300 * MS));
    }

    @Test
    void restoresOnlyTheSameLiveRadioItPaused() {
        var destroyed = new AtomicBoolean();
        var original = player(true, destroyed);
        var frozen = ShopPreview.freeze(original, false);
        assertSame(original, frozen);
        assertTrue(original.isPaused());
        var replacement = player(false, new AtomicBoolean());
        ShopPreview.restore(frozen, replacement);
        assertTrue(replacement.isPaused());
        assertTrue(original.isPaused());
        ShopPreview.restore(frozen, original);
        assertTrue(original.isPlaying());
        var secondFreeze = ShopPreview.freeze(original, false);
        destroyed.set(true);
        ShopPreview.restore(secondFreeze, original);
        assertTrue(original.isPaused());
    }

    @Test
    void preservesAnExistingPauseAndDoesNotInterruptSpeakerListeners() {
        assertNull(ShopPreview.freeze(null, false));
        var paused = player(false, new AtomicBoolean());
        var frozen = ShopPreview.freeze(paused, false);
        assertNull(frozen);
        ShopPreview.restore(frozen, paused);
        assertTrue(paused.isPaused());
        var speaker = player(true, new AtomicBoolean());
        assertNull(ShopPreview.freeze(speaker, true));
        assertTrue(speaker.isPlaying());
    }

    private static PlayerSongPlayer player(boolean playing, AtomicBoolean destroyed) {
        AtomicBoolean running = new AtomicBoolean(playing);
        return (PlayerSongPlayer) Proxy.newProxyInstance(ShopPreviewTest.class.getClassLoader(),
                new Class<?>[]{PlayerSongPlayer.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "isPlaying" -> running.get();
                    case "isPaused" -> !running.get();
                    case "isDestroyed" -> destroyed.get();
                    case "setPlaying" -> {
                        running.set((boolean) args[0]);
                        yield null;
                    }
                    default -> throw new AssertionError(method.getName());
                });
    }
}
