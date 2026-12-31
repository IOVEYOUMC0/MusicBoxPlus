package com.huidu.musicboxplus.module.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WebEditorSessionTest {
    @Test
    void savingAShorterSongDoesNotNarrowTheUndoRangeOrAffectOtherLinks() {
        var session = new WebEditorSession("owner", "song", 10);
        var original = session.includeSongBounds(71, 40001);
        assertEquals(original, session.includeSongBounds(24, 10000));
        assertEquals(new WebEditorSession.EditBounds(71, 50000), session.includeSongBounds(24, 50000));
        assertEquals(new WebEditorSession.EditBounds(119, 50000), session.includeSongBounds(119, 128));
        var fresh = new WebEditorSession("owner", "song", 10);
        assertEquals(new WebEditorSession.EditBounds(24, 10000), fresh.includeSongBounds(24, 10000));
    }
}
