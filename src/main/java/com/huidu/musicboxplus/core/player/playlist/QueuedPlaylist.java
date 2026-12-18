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
        queuedCurrent = song;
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
        } else if (source.hasNext()) {
            queuedCurrent = null;
            source.next();
        }
    }

    @Override
    public synchronized boolean hasNext() {
        return !pending.isEmpty() || source.hasNext();
    }

    @Override
    public synchronized MusicBoxSong getCurrent() {
        return queuedCurrent == null ? source.getCurrent() : queuedCurrent;
    }

    @Override
    public synchronized List<? extends MusicBoxSong> getNextSongs(int count) {
        int queuedCount = Math.min(count, pending.size());
        List<MusicBoxSong> next = new ArrayList<>(pending.subList(0, queuedCount));
        if (queuedCount < count) {
            next.addAll(source.getNextSongs(count - queuedCount));
        }
        return next;
    }

    @Override
    public synchronized boolean hasPrev() {
        return queuedCurrent != null || source.hasPrev();
    }

    @Override
    public synchronized List<? extends MusicBoxSong> getPrevSongs(int count) {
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
        if (count <= 0) {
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
        queuedCurrent = null;
        source.reset();
    }

    @Override
    public synchronized void first() {
        queuedCurrent = null;
        source.first();
    }

    @Override
    public synchronized void setSong(MusicBoxSong song) {
        int index = pending.indexOf(song);
        if (index >= 0) {
            queuedCurrent = pending.remove(index);
        } else if (song != queuedCurrent) {
            queuedCurrent = null;
            source.setSong(song);
        }
    }

    @Override
    public synchronized void updatePlaylist() {
        source.updatePlaylist();
    }
}
