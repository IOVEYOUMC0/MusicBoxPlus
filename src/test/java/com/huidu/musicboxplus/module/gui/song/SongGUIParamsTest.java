package com.huidu.musicboxplus.module.gui.song;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SongGUIParamsTest {
    @Test
    void shiftLeftTogglesFavoritesOnlyWhereConfigured() {
        var calls = new ArrayList<String>();
        var library = SongContainerGUI.SongGUIParams.builder()
                .onSongLeftClick((player, song) -> calls.add("play"))
                .onSongShiftLeftClick((player, song) -> calls.add("favorite"))
                .onSongRightClick((player, song) -> calls.add("queue"))
                .build();
        var other = SongContainerGUI.SongGUIParams.builder()
                .onSongLeftClick((player, song) -> calls.add("normal"))
                .build();

        library.leftClick(false).accept(null, null);
        library.leftClick(true).accept(null, null);
        library.getOnSongRightClick().accept(null, null);
        other.leftClick(true).accept(null, null);
        assertEquals(List.of("play", "favorite", "queue", "normal"), calls);
    }
}
