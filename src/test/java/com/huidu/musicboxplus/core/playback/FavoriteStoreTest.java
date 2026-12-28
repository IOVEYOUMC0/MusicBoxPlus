package com.huidu.musicboxplus.core.playback;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class FavoriteStoreTest {
    @TempDir Path temp;
    private final UUID owner = UUID.randomUUID();

    private static List<Integer> result(CompletionStage<List<Integer>> request) {
        return request.toCompletableFuture().join();
    }

    @Test
    void missingListIsReadOnlyAndTogglesPersistAcrossRestartsInInsertionOrder() {
        Path directory = temp.resolve(FavoriteStore.DIRECTORY);
        var store = new FavoriteStore(directory, Runnable::run);
        assertEquals(List.of(), result(store.list(owner)));
        assertFalse(Files.exists(directory));

        assertEquals(List.of(-5), result(store.toggle(owner, -5)));
        assertEquals(List.of(-5, 0), result(store.toggle(owner, 0)));
        assertEquals(List.of(0), result(store.toggle(owner, -5)));
        assertEquals(List.of(0, -5), result(store.toggle(owner, -5)));

        var restarted = new FavoriteStore(directory, Runnable::run);
        assertEquals(List.of(0, -5), result(restarted.list(owner)));
        assertEquals(List.of(), result(restarted.list(UUID.randomUUID())));
        result(restarted.toggle(owner, 0));
        result(restarted.toggle(owner, -5));
        assertEquals(List.of(), result(store.list(owner)));
    }

    @Test
    void deduplicatesAndRetainsUnrelatedKeysEvenIfMissingFromTheLibrary() throws IOException {
        Path file = temp.resolve(owner + ".txt");
        Files.write(file, List.of("42", "12", "42"));
        var store = new FavoriteStore(temp, Runnable::run);
        assertEquals(List.of(42, 12), result(store.list(owner)));
        assertEquals(List.of(42, 12, 27), result(store.toggle(owner, 27)));
        assertEquals(List.of("42", "12", "27"), Files.readAllLines(file));
    }

    @Test
    void malformedFileIsNeverOverwrittenAndRepairDoesNotRequireRestart() throws IOException {
        Path file = temp.resolve(owner + ".txt");
        var broken = List.of("1", "invalid", "2");
        Files.write(file, broken);
        var store = new FavoriteStore(temp, Runnable::run);
        var failure = assertThrows(CompletionException.class, () -> result(store.toggle(owner, 3)));
        assertInstanceOf(IOException.class, failure.getCause());
        assertEquals(broken, Files.readAllLines(file));
        Files.write(file, List.of("1", "2"));
        assertEquals(List.of(1, 2, 3), result(store.toggle(owner, 3)));
    }

    @Test
    void oneWorkerPerPlayerDrainsAcceptedReadsAndWritesInClickOrder() {
        var jobs = new ArrayDeque<Runnable>();
        var store = new FavoriteStore(temp, jobs::add);
        var add = store.toggle(owner, 1);
        var read = store.list(owner);
        var remove = store.toggle(owner, 1);
        var other = store.toggle(UUID.randomUUID(), 2);
        assertEquals(2, jobs.size());
        jobs.removeLast().run();
        assertEquals(List.of(2), result(other));
        assertFalse(add.toCompletableFuture().isDone());

        jobs.removeFirst().run();
        assertTrue(jobs.isEmpty());
        assertEquals(List.of(1), result(add));
        assertEquals(List.of(1), result(read));
        assertEquals(List.of(), result(remove));
    }

    @Test
    void fullQueueRejectsExcessRequestsWithoutLosingAcceptedWork() {
        var jobs = new ArrayDeque<Runnable>();
        var store = new FavoriteStore(temp, jobs::add);
        for (int i = 0; i < 31; i++) store.list(owner);
        var last = store.toggle(owner, 1);
        var rejected = store.toggle(owner, 2);
        assertTrue(rejected.toCompletableFuture().isCompletedExceptionally());
        jobs.removeFirst().run();
        assertEquals(List.of(1), result(last));
        assertEquals(List.of(1), result(new FavoriteStore(temp, Runnable::run).list(owner)));
    }

    @Test
    void executorRejectionDoesNotStrandSubsequentRequests() {
        var first = new AtomicBoolean(true);
        var store = new FavoriteStore(temp, work -> {
            if (first.getAndSet(false)) throw new RejectedExecutionException();
            work.run();
        });
        var failure = assertThrows(CompletionException.class, () -> result(store.toggle(owner, 1)));
        assertInstanceOf(RejectedExecutionException.class, failure.getCause());
        assertEquals(List.of(2), result(store.toggle(owner, 2)));
    }
}
