package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.player.playlist.ListPlaylist;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;
import com.huidu.musicboxplus.core.player.playlist.SingletonPlayList;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.PlayerMusicSource;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlaylistSnapshotTest {
    private final Map<Integer, MusicBoxSong> catalog = new HashMap<>();
    private final MusicBoxSong a = song("A");
    private final MusicBoxSong b = song("B");
    private final MusicBoxSong c = song("C");
    private final MusicBoxSong request = song("request");
    private final MusicBoxSong pending = song("pending");

    @Test
    void removedSongsCannotTransferPlaybackPositionToAnotherSong() {
        var source = new ListPlaylist(List.of(a, b, c), true);
        source.next();
        var snapshot = PlaylistSnapshot.capture(source);
        catalog.remove(a.getHash());
        var kept = (ListPlaylist) snapshot.restore(catalog::get).orElseThrow();
        assertEquals(0, kept.getCurrentIndex());
        assertSame(b, kept.getCurrent());
        catalog.put(a.getHash(), a);
        catalog.remove(b.getHash());
        var advanced = (ListPlaylist) snapshot.restore(catalog::get).orElseThrow();
        assertEquals(1, advanced.getCurrentIndex());
        assertSame(c, advanced.getCurrent());
        assertEquals(0, PlaylistSnapshot.restoredTick(2, 3, 420));
        assertEquals(421, PlaylistSnapshot.restoredTick(2, 2, 420));
    }

    @Test
    void preservesThePlayingOccurrenceOfARepeatedSong() {
        var source = new ListPlaylist(List.of(a, b, a, c), true);
        source.next();
        source.next();
        catalog.remove(b.getHash());
        var restored = (ListPlaylist) restore(source);
        assertEquals(1, restored.getCurrentIndex());
        assertSame(a, restored.getCurrent());
        assertEquals(List.of(c), restored.getNextSongs(2));
    }

    @Test
    void removedQueueEntryAdvancesToPendingThenSourceWithoutReplayingThePreviousSong() {
        var queue = requestedAfterB();
        catalog.remove(request.getHash());
        assertOrder(restore(queue), pending, c);
        catalog.remove(pending.getHash());
        assertOrder(restore(queue), c);
    }

    @Test
    void removedSourceEntryPlaysQueueWithoutSkippingTheNextSourceSong() {
        var queue = requestedAfterB();
        catalog.remove(b.getHash());
        assertOrder(restore(queue), request, pending, c);
        queue.back(1);
        assertSame(b, queue.getCurrent());
        assertOrder(restore(queue), pending, c);
    }

    @Test
    void queueBeforeFirstSurvivingSongRetainsItsPositionAcrossRepeatedSnapshots() {
        var queue = requestedAfterB();
        catalog.remove(a.getHash());
        catalog.remove(b.getHash());
        var restored = restore(queue);
        var snapshot = PlaylistSnapshot.capture(restored);
        assertEquals(-1, snapshot.index());
        assertEquals(request.getHash(), snapshot.playingHash());
        assertFalse(restored.hasPrev());
        assertTrue(restored.getPrevSongs(1).isEmpty());
        restored.back(1);
        assertOrder(restore(restored), request, pending, c);
        restored.first();
        assertOrder(restored, c, pending);
        catalog.remove(request.getHash());
        catalog.remove(pending.getHash());
        assertOrder(snapshot.restore(catalog::get).orElseThrow(), c);
    }

    @Test
    void missingSourceDoesNotDiscardTheRemainingQueue() {
        var queue = new QueuedPlaylist(new SingletonPlayList(a));
        queue.enqueue(request, false);
        queue.enqueue(pending, false);
        queue.next();
        catalog.remove(a.getHash());
        assertOrder(restore(queue), request, pending);
        catalog.remove(request.getHash());
        assertOrder(restore(queue), pending);
        catalog.remove(pending.getHash());
        assertTrue(PlaylistSnapshot.capture(queue).restore(catalog::get).isEmpty());
    }

    @Test
    void missingLastSongOnlyWrapsWhenPlaylistLoops() {
        catalog.remove(b.getHash());
        var bounded = new ListPlaylist(List.of(a, b), true);
        bounded.next();
        assertTrue(PlaylistSnapshot.capture(bounded).restore(catalog::get).isEmpty());
        var wrap = PlaylistSnapshot.capture(bounded).restore(catalog::get, LoopMode.ALL).orElseThrow();
        assertSame(a, wrap.getCurrent());
        assertFalse(wrap.hasNext(), "bounded source still needs a separate wrap decision");
        var looping = new ListPlaylist(List.of(a, b), false);
        looping.next();
        var restored = restore(looping);
        assertSame(a, restored.getCurrent());
        assertTrue(restored.hasNext());
        assertEquals(List.of(a, a), restored.getNextSongs(2));
    }

    @Test
    void invalidPositionsCannotBeCapturedAsPlayableSongs() {
        assertThrows(IllegalArgumentException.class, () ->
                new PlaylistSnapshot(true, List.of(1), -1, true, List.of(), null));
        assertThrows(IllegalArgumentException.class, () ->
                new PlaylistSnapshot(true, List.of(1), 1, true, List.of(), 2));
    }

    private QueuedPlaylist requestedAfterB() {
        var queue = new QueuedPlaylist(new ListPlaylist(List.of(a, b, c), true));
        queue.next();
        queue.enqueue(request, false);
        queue.enqueue(pending, false);
        queue.next();
        return queue;
    }

    private IPlayList restore(IPlayList playlist) {
        return PlaylistSnapshot.capture(playlist).restore(catalog::get).orElseThrow();
    }

    private static void assertOrder(IPlayList playlist, MusicBoxSong current, MusicBoxSong... rest) {
        assertSame(current, playlist.getCurrent());
        assertEquals(List.of(rest), playlist.getNextSongs(rest.length + 1));
        for (var song : rest) {
            assertTrue(playlist.tryNext());
            assertSame(song, playlist.getCurrent());
        }
        assertFalse(playlist.hasNext());
    }

    private MusicBoxSong song(String name) {
        var song = MusicBoxSong.fromPlayerMusic(new Fixture(new UUID(0, catalog.size()), name));
        catalog.put(song.getHash(), song);
        return song;
    }

    private record Fixture(UUID getUniqueId, String getName) implements PlayerMusicSource {
        public String getAuthor() { return "test"; }
        public int getBpm() { return 120; }
        public int getBeatSubdivision() { return 4; }
        public int getMaxTick() { return 4; }
    }
}
