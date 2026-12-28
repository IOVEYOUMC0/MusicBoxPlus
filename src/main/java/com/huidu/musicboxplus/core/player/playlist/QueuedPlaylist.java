package com.huidu.musicboxplus.core.player.playlist;

import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.song.MusicBoxSong;

import java.util.ArrayList;
import java.util.List;

/** A temporary queue played between songs in the underlying playlist. */
public final class QueuedPlaylist implements IPlayList {
    public static final int LIMIT = 32;

    private final IPlayList source;
    private final List<MusicBoxSong> pending = new ArrayList<>();
    private MusicBoxSong queuedCurrent;
    // When the previous source song disappeared, the first surviving song can still be ahead.
    private boolean beforeSourceStart;

    public QueuedPlaylist(IPlayList source) {
        this.source = source;
    }

    public IPlayList source() {
        return source;
    }

    public synchronized MusicBoxSong queuedCurrent() {
        return queuedCurrent;
    }

    public synchronized void restoreCurrent(MusicBoxSong song) {
        restoreCurrent(song, false);
    }

    public synchronized void restoreCurrent(MusicBoxSong song, boolean beforeSourceStart) {
        queuedCurrent = song;
        this.beforeSourceStart = song != null && beforeSourceStart;
    }

    public synchronized boolean beforeSourceStart() {
        return beforeSourceStart;
    }

    public synchronized List<MusicBoxSong> pending() {
        return List.copyOf(pending);
    }

    public synchronized boolean enqueue(MusicBoxSong song, boolean next) {
        if (pending.size() >= LIMIT) {
            return false;
        }
        if (next) {
            pending.addFirst(song);
        } else {
            pending.addLast(song);
        }
        return true;
    }

    public synchronized boolean remove(int index) {
        if (index < 0 || index >= pending.size()) {
            return false;
        }
        pending.remove(index);
        return true;
    }

    public synchronized boolean remove(int index, MusicBoxSong expected) {
        return index >= 0 && index < pending.size() && pending.get(index) == expected && remove(index);
    }

    public synchronized boolean moveToFront(int index, MusicBoxSong expected) {
        return index >= 0 && index < pending.size() && pending.get(index) == expected && move(index, 0);
    }

    public synchronized boolean move(int from, int to) {
        if (from < 0 || from >= pending.size() || to < 0 || to >= pending.size()) {
            return false;
        }
        MusicBoxSong song = pending.remove(from);
        pending.add(to, song);
        return true;
    }

    @Override
    public synchronized void next() {
        if (!pending.isEmpty()) {
            queuedCurrent = pending.removeFirst();
        } else if (beforeSourceStart) {
            restoreCurrent(null);
        } else if (source.hasNext()) {
            queuedCurrent = null;
            source.next();
        }
    }

    @Override
    public synchronized boolean hasNext() {
        return !pending.isEmpty() || beforeSourceStart || source.hasNext();
    }

    @Override
    public synchronized MusicBoxSong getCurrent() {
        return queuedCurrent == null ? source.getCurrent() : queuedCurrent;
    }

    @Override
    public synchronized List<? extends MusicBoxSong> getNextSongs(int count) {
        int queuedCount = Math.min(count, pending.size());
        List<MusicBoxSong> next = new ArrayList<>(pending.subList(0, queuedCount));
        if (beforeSourceStart && next.size() < count) {
            next.add(source.getCurrent());
        }
        if (next.size() < count) {
            next.addAll(source.getNextSongs(count - next.size()));
        }
        return next;
    }

    @Override
    public synchronized boolean hasPrev() {
        return !beforeSourceStart && (queuedCurrent != null || source.hasPrev());
    }

    @Override
    public synchronized List<? extends MusicBoxSong> getPrevSongs(int count) {
        if (beforeSourceStart) {
            return List.of();
        }
        if (queuedCurrent == null || count <= 0) {
            return new ArrayList<>(source.getPrevSongs(count));
        }
        List<MusicBoxSong> previous = new ArrayList<>();
        previous.add(source.getCurrent());
        if (count > 1) {
            previous.addAll(source.getPrevSongs(count - 1));
        }
        return previous;
    }

    @Override
    public synchronized void back(int count) {
        if (count <= 0 || beforeSourceStart) {
            return;
        }
        if (queuedCurrent != null) {
            queuedCurrent = null;
            count--;
        }
        if (count > 0) {
            source.back(count);
        }
    }

    @Override
    public synchronized int getSongNum(MusicBoxSong song) {
        return song == queuedCurrent ? -1 : source.getSongNum(song);
    }

    @Override
    public synchronized void reset() {
        restoreCurrent(null);
        source.reset();
    }

    @Override
    public synchronized void first() {
        restoreCurrent(null);
        source.first();
    }

    @Override
    public synchronized void setSong(MusicBoxSong song) {
        int index = pending.indexOf(song);
        if (index >= 0) {
            queuedCurrent = pending.remove(index);
        } else if (song != queuedCurrent) {
            restoreCurrent(null);
            source.setSong(song);
        }
    }

    @Override
    public synchronized void updatePlaylist() {
        source.updatePlaylist();
    }
}
