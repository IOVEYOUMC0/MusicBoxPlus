package com.huidu.musicboxplus.module.edit.io;

import com.huidu.musicboxplus.core.nbs.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NbsEditorConversionTest {
    @Test
    void importsOnlyAudibleNotesAtTheirOriginalTime() throws Exception {
        var raw = new RawNbsSong(5, 16, 10, 2, "", "", "", "", 1000, 4, false, 0, 0,
                List.of(new RawNbsNote(0, 0, 16, 45, 100, 100, 300),
                        new RawNbsNote(2, 0, 0, 45, 0, 100, 0),
                        new RawNbsNote(4, 1, 0, 45, 100, 100, 0),
                        new RawNbsNote(10, 0, 17, 45, 80, 90, 0)),
                List.of(new RawNbsLayer(0, "", false, 100, 100), new RawNbsLayer(1, "", false, 0, 100)),
                List.of(new RawNbsCustomInstrument("Tempo Changer", "", 45, false),
                        new RawNbsCustomInstrument("Sample", "sample.ogg", 45, false)));
        var notes = new ArrayList<List<Integer>>();
        var warnings = NBSImporter.importNotes(raw, 10,
                (pitch, tick, instrument) -> notes.add(List.of(pitch, tick, instrument)));
        assertEquals(List.of(List.of(12, 5, 0)), notes);
        assertTrue(warnings.containsAll(List.of("custom_to_harp", "tempo_remapped", "dynamics_flattened")));
    }
}
