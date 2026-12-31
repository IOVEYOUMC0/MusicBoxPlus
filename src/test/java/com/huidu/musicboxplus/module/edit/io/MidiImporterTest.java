package com.huidu.musicboxplus.module.edit.io;

import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MidiImporterTest {
    @Test
    void timelineEndFitsInAnIntegerAndLongTracksCannotWrapBackToTheStart() throws IOException {
        assertEquals(40000, MidiImporter.convertMidiTickToEditorTick(960000, 96, 4));
        assertEquals(Integer.MAX_VALUE - 1, MidiImporter.convertMidiTickToEditorTick(Integer.MAX_VALUE - 1, 1, 1));
        assertThrows(IOException.class, () -> MidiImporter.convertMidiTickToEditorTick(Integer.MAX_VALUE, 1, 1));
        assertThrows(IOException.class, () -> MidiImporter.convertMidiTickToEditorTick(1L << 32, 1, 1));
    }
}
