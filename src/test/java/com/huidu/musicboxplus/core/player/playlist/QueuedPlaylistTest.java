package com.huidu.musicboxplus.core.player.playlist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.PlayerMusicSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

class QueuedPlaylistTest {
    @Test
    void queuePlaysBeforeTheNextPlaylistTrackWithoutMovingItsCursor() {
        MusicBoxSong first = song("first");
        MusicBoxSong second = song("second");
        MusicBoxSong tail = song("tail");
        MusicBoxSong priority = song("priority");
        var source = new ListPlaylist(List.of(first, second), true);
        var queue = new QueuedPlaylist(source);
        assertTrue(queue.enqueue(tail, false));
        assertTrue(queue.enqueue(priority, true));
        assertEquals(List.of(priority, tail, second), queue.getNextSongs(3));
        queue.next();
        assertSame(priority, queue.getCurrent());
        assertSame(first, source.getCurrent());
        queue.next();
        assertSame(tail, queue.getCurrent());
        queue.next();
        assertSame(second, queue.getCurrent());
        assertFalse(queue.hasNext());
        assertEquals(List.of(first, second), source.getSongsSnapshot());
    }

    @Test
    void queueCapsEditsAndKeepsTheCurrentSong() {
        MusicBoxSong first = song("first");
        MusicBoxSong queued = song("queued");
        var queue = new QueuedPlaylist(new SingletonPlayList(first));
        for (int i = 0; i < QueuedPlaylist.LIMIT; i++) {
            assertTrue(queue.enqueue(queued, false));
        }
        assertFalse(queue.enqueue(first, true));
        assertFalse(queue.remove(0, first));
        assertTrue(queue.remove(0, queued));
        assertTrue(queue.enqueue(first, false));
        assertTrue(queue.move(QueuedPlaylist.LIMIT - 1, 0));
        assertSame(first, queue.pending().getFirst());
        assertSame(first, queue.getCurrent());
    }

    @Test
    void finishingTheLastQueuedSongHonorsTheUsersLoopSetting() {
        var first = song("first");
        var last = song("last");
        var queue = new QueuedPlaylist(new ListPlaylist(List.of(first, last), true));
        queue.next();
        queue.enqueue(song("request"), false);
        queue.next();
        assertFalse(queue.hasNext());
        queue.first();
        assertSame(first, queue.getCurrent());
    }

    private static MusicBoxSong song(String name) {
        return MusicBoxSong.fromPlayerMusic(new Fixture(UUID.randomUUID(), name));
    }

    private record Fixture(UUID getUniqueId, String getName) implements PlayerMusicSource {
        public String getAuthor() { return "test"; }
        public int getBpm() { return 120; }
        public int getBeatSubdivision() { return 4; }
        public int getMaxTick() { return 4; }
    }
}
