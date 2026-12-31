package com.huidu.musicboxplus.module.web;

import com.huidu.musicboxplus.module.edit.MusicNote;
import com.huidu.musicboxplus.module.edit.PlayerMusic;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImportApiHandlerTest {

    @Test
    void replacesOnlySongContentAndKeepsTheExistingIdentity() {
        PlayerMusic current = new PlayerMusic(UUID.randomUUID(), "Current", "Owner", UUID.randomUUID(),
                PlayerMusic.TimeSignature.FOUR_FOUR, 120, 4, 1234, 5678, List.of(new MusicNote(9, 0)), "old");
        PlayerMusic parsed = new PlayerMusic(UUID.randomUUID(), "  音色&.练习  ", "File", UUID.randomUUID(),
                PlayerMusic.TimeSignature.THREE_FOUR, 85, 8, 3456, 7890, List.of(new MusicNote(11, 32)), "new");

        PlayerMusic replacement = ImportApiHandler.replacement(current, parsed);
        assertEquals(current.getUniqueId(), replacement.getUniqueId());
        assertEquals(current.getAuthor(), replacement.getAuthor());
        assertEquals(current.getAuthorUUID(), replacement.getAuthorUUID());
        assertEquals(current.getCreatedAt(), replacement.getCreatedAt());
        assertEquals("音色.练习", replacement.getName());
        assertEquals(PlayerMusic.TimeSignature.THREE_FOUR, replacement.getTimeSignature());
        assertEquals(85, replacement.getBpm());
        assertEquals(8, replacement.getBeatSubdivision());
        assertEquals("new", replacement.getDescription());
        assertEquals(1, replacement.getNoteCount());
        assertEquals(32, replacement.getMaxTick());
        assertEquals(0, current.getMaxTick());
        assertEquals("Current", current.getName());

        parsed.setName("&&");
        assertEquals("Current", ImportApiHandler.replacement(current, parsed).getName());
    }

    @Test
    void anEmptyImportCannotClearExistingNotes() {
        var song = new PlayerMusic(UUID.randomUUID(), "Current", "Owner", UUID.randomUUID(),
                PlayerMusic.TimeSignature.FOUR_FOUR, 120, 4, 0, 0, List.of(new MusicNote(12, 40000)), "");
        var empty = song.snapshotWithoutNotes();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ImportApiHandler.replacement(song, empty));
        assertEquals(40000, song.getMaxTick());
        assertEquals(0, ImportApiHandler.replacement(empty, empty).getNoteCount());
    }

    @Test
    void acceptsRecognizedContentWithoutARecognizedExtension() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                ImportApiHandler.validateUploadFormat("no-extension", new byte[]{0, 0, 4, 16}));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                ImportApiHandler.validateUploadFormat("wrong.txt", new byte[]{'M', 'T', 'h', 'd'}));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () ->
                ImportApiHandler.validateUploadFormat("unknown.txt", new byte[]{1, 2, 3, 4}));
    }

    @Test
    void findsMultipartBoundaryWithoutConvertingBinaryBodyToString() {
        byte[] body = new byte[]{0, (byte) 0xFF, 12, '\r', '\n', '-', '-', 'm', 'b', 0};
        byte[] boundary = "\r\n--mb".getBytes(StandardCharsets.ISO_8859_1);

        assertEquals(3, ImportApiHandler.indexOf(body, boundary, 0));
        assertEquals(-1, ImportApiHandler.indexOf(body, boundary, 4));
    }
}
