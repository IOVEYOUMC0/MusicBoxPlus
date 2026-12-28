package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Versioned, bounded player data. Song keys can be zero or negative. */
record ResumeSnapshot(long savedAt, PlaylistSnapshot playlist, int tick, boolean paused,
                      float speed, LoopMode mode, int loops) {
    private static final int VERSION = 1;
    static final long MAX_AGE = Duration.ofDays(1).toMillis();
    static final int MAX_SONGS = 4096;
    private static final int MAX_BYTES = 64 + Integer.BYTES * (MAX_SONGS + QueuedPlaylist.LIMIT);

    ResumeSnapshot {
        if (savedAt <= 0 || tick < -1 || tick == Integer.MAX_VALUE || !Float.isFinite(speed)
                || speed <= 0 || loops < 0 || loops > 255 || mode == null) {
            throw new IllegalArgumentException("Invalid saved playback state");
        }
        // Keep the current track and its successors. Only use remaining space for predecessors.
        if (playlist.songs().size() > MAX_SONGS) {
            int start = Math.clamp(playlist.index(), 0, playlist.songs().size() - MAX_SONGS);
            playlist = new PlaylistSnapshot(true, playlist.songs().subList(start, start + MAX_SONGS),
                    playlist.index() - start, playlist.hasEnd(), playlist.pending(), playlist.queuedCurrent());
        }
    }

    int nextTick(int restoredHash, int lastTick) {
        return Math.min(lastTick, PlaylistSnapshot.restoredTick(playlist.playingHash(), restoredHash, tick));
    }

    byte[] encode() {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeByte(VERSION);
            out.writeLong(savedAt);
            out.writeInt(tick);
            out.writeBoolean(paused);
            out.writeFloat(speed);
            out.writeUTF(mode.getKey());
            out.writeByte(loops);
            out.writeBoolean(playlist.list());
            out.writeInt(playlist.index());
            out.writeBoolean(playlist.hasEnd());
            out.writeBoolean(playlist.queuedCurrent() != null);
            if (playlist.queuedCurrent() != null) out.writeInt(playlist.queuedCurrent());
            writeKeys(out, playlist.songs());
            writeKeys(out, playlist.pending());
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
        return bytes.toByteArray();
    }

    private static void writeKeys(DataOutputStream out, List<Integer> keys) throws IOException {
        out.writeShort(keys.size());
        for (int key : keys) out.writeInt(key);
    }

    private static List<Integer> readKeys(DataInputStream in, int limit) throws IOException {
        int size = in.readUnsignedShort();
        if (size > limit) throw new IOException("Too many song keys");
        var keys = new ArrayList<Integer>(size);
        for (int i = 0; i < size; i++) keys.add(in.readInt());
        return keys;
    }

    static Optional<ResumeSnapshot> decode(byte[] bytes, long now) {
        if (bytes == null || bytes.length > MAX_BYTES) return Optional.empty();
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readUnsignedByte() != VERSION) return Optional.empty();
            long savedAt = in.readLong();
            if (savedAt <= 0 || savedAt > now || now - savedAt > MAX_AGE) return Optional.empty();
            int tick = in.readInt();
            boolean paused = in.readBoolean();
            float speed = in.readFloat();
            String key = in.readUTF();
            LoopMode mode = LoopMode.fromKey(key);
            if (!mode.getKey().equals(key)) return Optional.empty();
            int loops = in.readUnsignedByte();
            boolean list = in.readBoolean();
            int index = in.readInt();
            boolean hasEnd = in.readBoolean();
            Integer current = in.readBoolean() ? in.readInt() : null;
            List<Integer> songs = readKeys(in, MAX_SONGS);
            List<Integer> pending = readKeys(in, QueuedPlaylist.LIMIT);
            if (in.available() != 0 || (!list && songs.size() != 1)) return Optional.empty();
            var playlist = new PlaylistSnapshot(list, songs, index, hasEnd, pending, current);
            return Optional.of(new ResumeSnapshot(savedAt, playlist, tick, paused, speed, mode, loops));
        } catch (IOException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }
}
