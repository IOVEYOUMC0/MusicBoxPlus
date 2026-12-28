package com.huidu.musicboxplus.core.playback;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** Personal, ordered catalog keys. Missing songs stay on disk until their next appearance. */
public final class FavoriteStore {
    public static final String DIRECTORY = "favorites";
    private static final int MAX_PENDING = 32;
    private final Path directory;
    private final Executor io;
    private final Map<UUID, ArrayDeque<Request>> pending = new HashMap<>();

    private record Request(Integer toggle, CompletableFuture<List<Integer>> result) {}

    public FavoriteStore(Path directory, Executor io) {
        this.directory = directory;
        this.io = io;
    }

    public CompletionStage<List<Integer>> list(UUID owner) {
        return submit(owner, null);
    }

    public CompletionStage<List<Integer>> toggle(UUID owner, int key) {
        return submit(owner, key);
    }

    // One worker drains each player's requests in click order, including a list requested
    // immediately after a toggle. Already accepted clicks can drain during executor shutdown.
    private synchronized CompletionStage<List<Integer>> submit(UUID owner, Integer toggle) {
        var queue = pending.computeIfAbsent(owner, ignored -> new ArrayDeque<>());
        if (queue.size() >= MAX_PENDING) {
            return CompletableFuture.failedFuture(new RejectedExecutionException("Too many favorite requests"));
        }
        var result = new CompletableFuture<List<Integer>>();
        queue.addLast(new Request(toggle, result));
        if (queue.size() == 1) {
            try {
                io.execute(() -> drain(owner, queue));
            } catch (RuntimeException failure) {
                pending.remove(owner);
                result.completeExceptionally(failure);
            }
        }
        return result;
    }

    private void drain(UUID owner, ArrayDeque<Request> queue) {
        while (true) {
            Request request;
            synchronized (this) {
                request = queue.getFirst();
            }
            try {
                request.result.complete(apply(directory.resolve(owner + ".txt"), request.toggle));
            } catch (IOException | RuntimeException failure) {
                request.result.completeExceptionally(failure);
            }
            synchronized (this) {
                queue.removeFirst();
                if (queue.isEmpty()) {
                    pending.remove(owner);
                    return;
                }
            }
        }
    }

    private List<Integer> apply(Path file, Integer toggle) throws IOException {
        var keys = new LinkedHashSet<Integer>();
        if (!Files.notExists(file)) {
            // A failed or malformed read must never be saved back as an empty collection.
            try (var reader = Files.newBufferedReader(file)) {
                for (String line; (line = reader.readLine()) != null;) {
                    keys.add(Integer.valueOf(line));
                }
            } catch (NumberFormatException invalid) {
                throw new IOException("Invalid favorite key in " + file, invalid);
            }
        }
        if (toggle != null) {
            if (!keys.add(toggle)) keys.remove(toggle);
            Files.createDirectories(directory);
            Path temp = Files.createTempFile(directory, ".favorites-", ".tmp");
            try {
                try (var writer = Files.newBufferedWriter(temp)) {
                    for (int key : keys) {
                        writer.write(Integer.toString(key));
                        writer.newLine();
                    }
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        return List.copyOf(keys);
    }
}
