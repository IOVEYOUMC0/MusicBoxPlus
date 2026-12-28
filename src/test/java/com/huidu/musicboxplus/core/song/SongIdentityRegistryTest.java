package com.huidu.musicboxplus.core.song;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SongIdentityRegistryTest {
    @TempDir Path root;
    private final List<String> warnings = new ArrayList<>();

    private Path index() {
        return root.resolve("song-identities.json");
    }

    private Path write(String path, String content) throws IOException {
        Path target = root.resolve(path);
        Files.createDirectories(target.getParent());
        return Files.writeString(target, content);
    }

    private Map<String, SongIdentityRegistry.Identity> scan(String... names) throws IOException {
        var paths = new LinkedHashMap<String, SongIdentityRegistry.Source>();
        for (String name : names) {
            byte[] data = SongIdentityRegistry.readFile(root.resolve(name));
            paths.put(name, SongIdentityRegistry.Source.of(name.hashCode(), data));
        }
        return SongIdentityRegistry.reconcile(index(), paths, warnings::add);
    }

    @Test
    void oldDiscsAndDatabaseRowsStillResolveAfterMoveAndPathReuse() throws IOException {
        var first = write("old/a.nbs", "version 1");
        var legacy = scan("old/a.nbs").get("old/a.nbs");
        assertEquals("old/a.nbs".hashCode(), legacy.key());
        Files.move(first, root.resolve("new.nbs"));
        write("old/a.nbs", "entirely different song");
        var next = scan("old/a.nbs", "new.nbs");
        assertEquals(legacy, next.get("new.nbs"));
        assertNotEquals(legacy.key(), next.get("old/a.nbs").key());
        assertNotEquals(legacy.id(), next.get("old/a.nbs").id());
        assertEquals(next, scan("new.nbs", "old/a.nbs"));
        write("new.nbs", "edited in place");
        assertEquals(next, scan("new.nbs", "old/a.nbs"));
    }

    @Test
    void swapAndRestoreRetainBothKeys() throws IOException {
        var first = write("a.nbs", "A");
        var second = write("b.nbs", "B");
        Files.setLastModifiedTime(second, Files.getLastModifiedTime(first));
        var old = scan("a.nbs", "b.nbs");
        Files.move(root.resolve("a.nbs"), root.resolve("other"));
        Files.move(root.resolve("b.nbs"), root.resolve("a.nbs"));
        Files.move(root.resolve("other"), root.resolve("b.nbs"));
        var swapped = scan("a.nbs", "b.nbs");
        assertEquals(old.get("a.nbs"), swapped.get("b.nbs"));
        assertEquals(old.get("b.nbs"), swapped.get("a.nbs"));
        scan();
        assertEquals(swapped, scan("b.nbs", "a.nbs"));
    }

    @Test
    void duplicateCopiesStayIndependentAndAmbiguousMovesAreNotGuessed() throws IOException {
        write("a.nbs", "duplicate");
        write("b.nbs", "duplicate");
        var first = scan("a.nbs", "b.nbs");
        assertNotEquals(first.get("a.nbs"), first.get("b.nbs"));
        scan();
        assertEquals(first, scan("a.nbs", "b.nbs"));
        Files.move(root.resolve("b.nbs"), root.resolve("c.nbs"));
        var moved = scan("c.nbs", "a.nbs");
        assertEquals(first.get("b.nbs"), moved.get("c.nbs"));
        assertEquals(first.get("a.nbs"), moved.get("a.nbs"));
        Files.move(root.resolve("a.nbs"), root.resolve("d.nbs"));
        Files.move(root.resolve("c.nbs"), root.resolve("e.nbs"));
        var ambiguous = scan("d.nbs", "e.nbs");
        assertTrue(Collections.disjoint(first.values(), ambiguous.values()));
        assertFalse(warnings.isEmpty());
        assertEquals(ambiguous, scan("e.nbs", "d.nbs"));
    }

    @Test
    void ambiguousCopiesDoNotGiveTheirOriginalKeyToAReplacement() throws IOException {
        Path original = write("a.nbs", "A");
        var old = scan("a.nbs").get("a.nbs");
        Files.move(original, root.resolve("b.nbs"));
        Files.copy(root.resolve("b.nbs"), root.resolve("c.nbs"));
        write("a.nbs", "replacement");
        var next = scan("a.nbs", "b.nbs", "c.nbs");
        assertTrue(next.values().stream().noneMatch(song -> song.key().equals(old.key()) || song.id().equals(old.id())));
        assertFalse(warnings.isEmpty());
        assertEquals(next, scan("c.nbs", "b.nbs", "a.nbs"));
    }

    @Test
    void negativeOneIsAValidLegacyKey() throws IOException {
        var file = write("EIPVTZ^.nbs", "A");
        var first = scan("EIPVTZ^.nbs").get("EIPVTZ^.nbs");
        assertEquals(-1, first.key());
        Files.move(file, root.resolve("renamed.nbs"));
        assertEquals(first, scan("renamed.nbs").get("renamed.nbs"));
    }

    @Test
    void legacyBaseNameCollisionsUseDistinctPathsUnderAResolvedRoot() throws IOException {
        int legacy = "same.nbs".hashCode();
        var paths = new LinkedHashMap<String, SongIdentityRegistry.Source>();
        paths.put("x/same.nbs", SongIdentityRegistry.Source.of(legacy, new byte[]{1}));
        paths.put("y/same.nbs", SongIdentityRegistry.Source.of(legacy, new byte[]{2}));
        var first = SongIdentityRegistry.reconcile(index(), paths, warnings::add);
        assertEquals(legacy, first.get("y/same.nbs").key());
        assertNotEquals(legacy, first.get("x/same.nbs").key());
        assertEquals(first, SongIdentityRegistry.reconcile(index(), paths.reversed(), warnings::add));
    }

    @Test
    void legacyCollisionKeepsPreviousWinnerAndAssignsDistinctStableKeys() throws IOException {
        assertEquals("Aa.nbs".hashCode(), "BB.nbs".hashCode());
        write("Aa.nbs", "A");
        write("BB.nbs", "B");
        var result = scan("Aa.nbs", "BB.nbs");
        assertEquals("BB.nbs".hashCode(), result.get("BB.nbs").key());
        assertNotEquals(result.get("Aa.nbs").key(), result.get("BB.nbs").key());
        assertEquals(result, scan("BB.nbs", "Aa.nbs"));
    }

    @Test
    void removedKeysAreReservedWhenAnotherFileArrivesAtThatPath() throws IOException {
        write("a.nbs", "first");
        var old = scan("a.nbs").get("a.nbs");
        scan();
        write("a.nbs", "replacement");
        var replacement = scan("a.nbs").get("a.nbs");
        assertNotEquals(old.key(), replacement.key());
        write("elsewhere.nbs", "first");
        assertEquals(old, scan("elsewhere.nbs", "a.nbs").get("elsewhere.nbs"));
    }

    @Test
    void corruptIndexOrBrokenScanIsNeverSilentlyOverwritten() throws IOException {
        write("a.nbs", "A");
        scan("a.nbs");
        String original = Files.readString(index());
        assertThrows(IOException.class, () -> scan("a.nbs", "missing.nbs"));
        assertEquals(original, Files.readString(index()));
        var json = JsonParser.parseString(original).getAsJsonObject();
        var entries = json.getAsJsonArray("songs");
        entries.add(entries.get(0));
        String duplicate = json.toString();
        entries.remove(1);
        entries.get(0).getAsJsonObject().getAsJsonObject("identity").remove("key");
        for (String broken : List.of("", "{", "{}", duplicate, json.toString())) {
            Files.writeString(index(), broken);
            assertThrows(IOException.class, () -> scan("a.nbs"));
            assertEquals(broken, Files.readString(index()));
        }
    }

    @Test
    void uuidLookupsSurviveSearchCacheAndKeywordResets() {
        UUID id = UUID.randomUUID();
        var snapshot = new CatalogSnapshot<>(new Object(), List.of("A"), Map.of(), Map.of(),
                Map.of(1, "A"), Map.of(id, "A"), Map.of(), 100);
        var changed = snapshot.withKeywords(Map.of()).withFreshCache(2);
        assertEquals("A", changed.findById(id.toString()).orElseThrow());
        assertTrue(changed.findById(UUID.randomUUID().toString()).isEmpty());
        assertTrue(changed.findById("invalid").isEmpty());
        assertEquals("A", changed.hashes.get(1));
    }
}
