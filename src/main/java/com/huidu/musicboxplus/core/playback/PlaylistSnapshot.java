package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.player.playlist.ListPlaylist;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;
import com.huidu.musicboxplus.core.player.playlist.SingletonPlayList;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/** The source position and the temporary queue are independent, even during a queued song. */
public record PlaylistSnapshot(boolean list, List<Integer> songs, int index, boolean hasEnd,
                               List<Integer> pending, Integer queuedCurrent) {
    public PlaylistSnapshot {
        songs = List.copyOf(songs);
        pending = List.copyOf(pending);
        // -1 means the queue precedes the first surviving source song.
        boolean beforeFirst = index == -1 && list && queuedCurrent != null;
        if (songs.isEmpty() || (index < 0 && !beforeFirst) || index >= songs.size() || pending.size() > QueuedPlaylist.LIMIT) {
            throw new IllegalArgumentException("Invalid playback position or queue size");
        }
    }

    public int playingHash() {
        return queuedCurrent != null ? queuedCurrent : songs.get(index);
    }

    public static PlaylistSnapshot capture(IPlayList playlist) {
        if (playlist == null || playlist.getCurrent() == null) return null;
        if (playlist instanceof QueuedPlaylist queue) {
            synchronized (queue) {
                PlaylistSnapshot base = capture(queue.source());
                if (base == null) return null;
                var current = queue.queuedCurrent();
                return new PlaylistSnapshot(base.list, base.songs, queue.beforeSourceStart() ? -1 : base.index, base.hasEnd,
                        queue.pending().stream().map(song -> song.getHash()).toList(),
                        current == null ? null : current.getHash());
            }
        }
        if (playlist instanceof ListPlaylist source) {
            var hashes = source.getSongsSnapshot().stream().map(MusicBoxSong::getHash).toList();
            return new PlaylistSnapshot(true, hashes, source.getCurrentIndex(), source.hasEnd(), List.of(), null);
        }
        return new PlaylistSnapshot(false, List.of(playlist.getCurrent().getHash()), 0, false, List.of(), null);
    }

    public Optional<IPlayList> restore(LoopMode mode) {
        return restore(hash -> MusicBoxSongManager.findSongByHash(hash).orElse(null), mode);
    }

    Optional<IPlayList> restore(IntFunction<MusicBoxSong> lookup) {
        return restore(lookup, LoopMode.OFF);
    }

    Optional<IPlayList> restore(IntFunction<MusicBoxSong> lookup, LoopMode mode) {
        var available = new ArrayList<MusicBoxSong>();
        int position = -1;
        boolean sourceCurrentAvailable = false;
        for (int i = 0; i < songs.size(); i++) {
            MusicBoxSong song = lookup.apply(songs.get(i));
            if (song != null) {
                // Track the last played source entry by position, including repeated songs.
                if (i <= index) position = available.size();
                if (i == index) sourceCurrentAvailable = true;
                available.add(song);
            }
        }
        var waiting = new ArrayList<MusicBoxSong>();
        for (int key : pending) {
            MusicBoxSong song = lookup.apply(key);
            if (song != null) waiting.add(song);
        }
        MusicBoxSong current = queuedCurrent == null ? null : lookup.apply(queuedCurrent);
        if (current == null && (queuedCurrent != null || !sourceCurrentAvailable)) {
            // The playing entry is gone. Follow next() semantics: queue first, then source.
            if (!waiting.isEmpty()) {
                current = waiting.removeFirst();
            } else if (++position >= available.size()) {
                if (available.isEmpty() || !list || (hasEnd && mode != LoopMode.ALL)) return Optional.empty();
                position = 0;
            }
        }
        IPlayList source;
        if (available.isEmpty()) {
            // Nothing to return to once the queue finishes.
            source = new SingletonPlayList(current);
            current = null;
        } else if (list) {
            if (position < 0 && !hasEnd) position = available.size() - 1;
            ListPlaylist restored = new ListPlaylist(available, hasEnd);
            for (int i = 0; i < position; i++) restored.next();
            source = restored;
        } else {
            source = new SingletonPlayList(available.getFirst());
        }
        if (waiting.isEmpty() && current == null) return Optional.of(source);
        QueuedPlaylist queue = new QueuedPlaylist(source);
        for (MusicBoxSong song : waiting) queue.enqueue(song, false);
        if (current != null) queue.restoreCurrent(current, position < 0);
        return Optional.of(queue);
    }

    public static int restoredTick(int savedHash, int restoredHash, int lastTick) {
        // seek emits its argument on the next pulse. The saved tick has already played.
        return savedHash == restoredHash ? Math.max(0, lastTick + 1) : 0;
    }
}
