package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.api.player.loop.LoopMode;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class ResumeSnapshotTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final PlaylistSnapshot QUEUED = new PlaylistSnapshot(
            true, List.of(-7, 42, -7), 2, true, List.of(Integer.MIN_VALUE, 5), 0);

    @Test
    void savesThePlayingQueueEntrySeparatelyFromThePlaylistAndPause() {
        for (LoopMode mode : LoopMode.values()) {
            var snapshot = new ResumeSnapshot(NOW, QUEUED, 421, true, 1.25f, mode, 255);
            var recovered = ResumeSnapshot.decode(snapshot.encode(), NOW + 1).orElseThrow();
            assertEquals(snapshot, recovered);
            assertEquals(422, recovered.nextTick(0, 900));
            assertEquals(0, recovered.nextTick(-7, 900));
            assertEquals(100, recovered.nextTick(0, 100));
        }
    }

    @Test
    void preservesAnUnstartedSongAndQueueBeforeFirstSourceEntry() {
        var before = new PlaylistSnapshot(true, List.of(1), -1, true, List.of(2), -5);
        var saved = new ResumeSnapshot(NOW, before, -1, false, 1f, LoopMode.OFF, 0);
        assertEquals(saved, ResumeSnapshot.decode(saved.encode(), NOW).orElseThrow());
        assertEquals(0, saved.nextTick(-5, 200));
    }

    @Test
    void boundsTheStoredWindowAndAlwaysIncludesCurrentSongAndQueue() {
        var songs = IntStream.range(0, 50_000).boxed().toList();
        for (int index : List.of(0, 3456, 49998, 49999)) {
            var large = new PlaylistSnapshot(true, songs, index, true, List.of(-1, 900), null);
            var saved = new ResumeSnapshot(NOW, large, 15, false, 0.5f, LoopMode.OFF, 0);
            assertTrue(saved.encode().length < 17_000);
            var restored = ResumeSnapshot.decode(saved.encode(), NOW).orElseThrow().playlist();
            assertEquals(index, restored.playingHash());
            assertEquals(ResumeSnapshot.MAX_SONGS, restored.songs().size());
            assertEquals(large.pending(), restored.pending());
            if (index < 49999) assertEquals(index + 1, restored.songs().get(restored.index() + 1));
        }
    }

    @Test
    void rejectsStaleFutureAndInvalidRecords() {
        var saved = new ResumeSnapshot(NOW, QUEUED, 0, false, 1f, LoopMode.SINGLE, 1);
        byte[] bytes = saved.encode();
        assertTrue(ResumeSnapshot.decode(bytes, NOW + ResumeSnapshot.MAX_AGE).isPresent());
        assertTrue(ResumeSnapshot.decode(bytes, NOW + ResumeSnapshot.MAX_AGE + 1).isEmpty());
        assertTrue(ResumeSnapshot.decode(bytes, NOW - 1).isEmpty());
        assertTrue(ResumeSnapshot.decode(null, NOW).isEmpty());
        assertTrue(ResumeSnapshot.decode(new byte[200_000], NOW).isEmpty());
        for (int length = 0; length < bytes.length; length++) {
            assertTrue(ResumeSnapshot.decode(Arrays.copyOf(bytes, length), NOW).isEmpty());
        }
        assertTrue(ResumeSnapshot.decode(Arrays.copyOf(bytes, bytes.length + 1), NOW).isEmpty());
        assertTrue(ResumeSnapshot.decode(ByteBuffer.wrap(bytes.clone()).putInt(9, -2).array(), NOW).isEmpty());
        assertTrue(ResumeSnapshot.decode(ByteBuffer.wrap(bytes.clone()).putFloat(14, Float.NaN).array(), NOW).isEmpty());
        bytes[0]++;
        assertTrue(ResumeSnapshot.decode(bytes, NOW).isEmpty());
    }

    @Test
    void rejectsInvalidSpeedAndLoopCountBeforeSaving() {
        for (float speed : new float[] {0, -1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new ResumeSnapshot(NOW, QUEUED, 0, false, speed, LoopMode.ALL, 0));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new ResumeSnapshot(NOW, QUEUED, 0, false, 1f, LoopMode.ALL, 256));
    }
}
