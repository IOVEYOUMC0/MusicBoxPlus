package com.huidu.musicboxplus.core.song;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.huidu.musicboxplus.core.nbs.NbsReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Persistent identities for file-backed songs. The integer is the compatibility key used by
 * old discs, SQL rows, text displays and the public API. Never recycle it, even after removal.
 * Reconcile the entire scan before publishing so a move cannot depend on loader completion order.
 */
final class SongIdentityRegistry {
    private static final Gson JSON = new Gson();
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final int VERSION = 1;

    record Identity(UUID id, Integer key) {}
    record Source(int legacyKey, String digest) {
        static Source of(int legacyKey, byte[] data) {
            try {
                var digest = MessageDigest.getInstance("SHA-256").digest(data);
                return new Source(legacyKey, HexFormat.of().formatHex(digest));
            } catch (NoSuchAlgorithmException impossible) {
                throw new AssertionError(impossible);
            }
        }
    }
    private record Entry(Identity identity, String path, String digest, boolean missing) {}
    private record PreviousFile(String path, String digest) {}
    private record Index(int version, List<Entry> songs) {}

    private SongIdentityRegistry() {}

    static Map<String, Identity> reconcile(Path index, Map<String, Source> files, Consumer<String> warn)
            throws IOException {
        var previous = read(index);
        Map<String, Entry> live = new HashMap<>();
        Map<PreviousFile, Identity> missing = new HashMap<>();
        Set<Integer> reserved = new HashSet<>();
        Set<UUID> ids = new HashSet<>();
        for (Entry entry : previous) {
            if (entry == null || entry.identity == null || entry.identity.id == null || entry.identity.key == null
                    || entry.path == null || entry.path.isBlank() || entry.digest == null
                    || !SHA256.matcher(entry.digest).matches()
                    || !ids.add(entry.identity.id) || !reserved.add(entry.identity.key)
                    || (!entry.missing && live.put(entry.path, entry) != null)) {
                throw new IOException("Invalid or duplicate song identity in " + index);
            }
            if (entry.missing) {
                missing.put(new PreviousFile(entry.path, entry.digest), entry.identity);
            }
        }

        Map<String, Identity> resolved = new HashMap<>();
        Set<Identity> used = new HashSet<>();
        Map<String, List<String>> incoming = new HashMap<>();
        for (var file : files.entrySet()) {
            String path = file.getKey();
            Entry old = live.get(path);
            String digest = file.getValue().digest;
            // Restoring identical copies to their former paths is unambiguous even if the
            // files went missing for a whole scan. A live song still wins over any retired one.
            Identity exact = old == null ? missing.get(new PreviousFile(path, digest))
                    : old.digest.equals(digest) ? old.identity : null;
            if (exact != null) {
                resolved.put(path, exact);
                used.add(exact);
            } else {
                incoming.computeIfAbsent(digest, ignored -> new ArrayList<>()).add(path);
            }
        }

        // Match unique moves before in-place edits, including two songs swapping filenames.
        Map<String, List<Entry>> unmatched = new HashMap<>();
        for (Entry old : previous) {
            if (!used.contains(old.identity)) {
                unmatched.computeIfAbsent(old.digest, ignored -> new ArrayList<>()).add(old);
            }
        }
        Set<Identity> ambiguous = new HashSet<>();
        incoming.forEach((digest, paths) -> {
            var candidates = unmatched.get(digest);
            if (candidates == null) return;
            if (paths.size() == 1 && candidates.size() == 1) {
                Identity identity = candidates.getFirst().identity;
                resolved.put(paths.getFirst(), identity);
                used.add(identity);
            } else {
                // The original may also have been replaced. Do not let an unrelated file
                // at the old path claim this identity via the in-place edit fallback below.
                for (Entry candidate : candidates) ambiguous.add(candidate.identity);
                warn.accept("Ambiguous song move, keeping identities separate: " + paths.getFirst()
                        + " (" + candidates.size() + " previous, " + paths.size() + " current)");
            }
        });

        // A file edited in place keeps its identity. An old path reused after a move does not.
        // On the first scan keep the previous catalog's last-wins rule for colliding legacy hashes.
        Map<Integer, String> legacyOwners = new HashMap<>();
        for (String path : files.keySet()) {
            if (resolved.containsKey(path)) continue;
            Entry old = live.get(path);
            if (old != null && !ambiguous.contains(old.identity) && used.add(old.identity)) {
                resolved.put(path, old.identity);
            } else {
                legacyOwners.put(files.get(path).legacyKey, path);
            }
        }
        for (String path : files.keySet()) {
            if (resolved.containsKey(path)) continue;
            int key = files.get(path).legacyKey;
            UUID id = UUID.randomUUID();
            if (!path.equals(legacyOwners.get(key)) || !reserved.add(key)) {
                warn.accept("Song path key already reserved, assigning a separate key for " + path);
                key = id.hashCode();
                while (legacyOwners.containsKey(key) || !reserved.add(key)) key++;
            }
            resolved.put(path, new Identity(id, key));
        }

        List<Entry> updated = new ArrayList<>();
        files.forEach((path, source) -> updated.add(new Entry(resolved.get(path), path, source.digest, false)));
        for (Entry old : previous) {
            if (!used.contains(old.identity)) {
                updated.add(old.missing ? old : new Entry(old.identity, old.path, old.digest, true));
            }
        }
        updated.sort(Comparator.comparingInt(entry -> entry.identity.key));
        if (!updated.equals(previous)) write(index, updated);
        return resolved;
    }

    // Hash and parse the same bounded bytes on the song loader. A rename can swap
    // two files with identical sizes and timestamps, so neither is a reliable cache key.
    static byte[] readFile(Path file) throws IOException {
        var before = Files.readAttributes(file, BasicFileAttributes.class);
        if (before.size() > NbsReader.MAX_FILE_BYTES) throw new IOException("Oversized song: " + file);
        byte[] data = new byte[(int) before.size()];
        try (var input = Files.newInputStream(file)) {
            if (input.readNBytes(data, 0, data.length) != data.length || input.read() != -1
                    || !Files.getLastModifiedTime(file).equals(before.lastModifiedTime())) {
                throw new IOException("Song changed during scan: " + file);
            }
        }
        return data;
    }

    private static List<Entry> read(Path index) throws IOException {
        if (Files.notExists(index)) return List.of();
        try (var reader = Files.newBufferedReader(index)) {
            Index data = JSON.fromJson(reader, Index.class);
            if (data == null || data.version != VERSION || data.songs == null) {
                throw new IOException("Missing or unsupported song identity index version: " + index);
            }
            return data.songs;
        } catch (JsonParseException | IllegalArgumentException failure) {
            throw new IOException("Cannot read song identities from " + index, failure);
        }
    }

    private static void write(Path index, List<Entry> songs) throws IOException {
        Path temp = Files.createTempFile(index.toAbsolutePath().getParent(), ".song-identities-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temp)) {
                JSON.toJson(new Index(VERSION, songs), writer);
            }
            Files.move(temp, index, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
