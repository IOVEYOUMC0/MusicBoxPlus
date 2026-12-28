package com.huidu.musicboxplus.module.edit.gui;

import com.huidu.musicboxplus.module.edit.MusicNote;
import com.huidu.musicboxplus.module.edit.PlayerMusic;
import com.huidu.musicboxplus.module.edit.publish.PublishedMusic;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PublishedMusicPreviewTest {
    @Test
    void onlyTheDisplayedApprovedVersionMayBePreviewed() {
        var music = new PlayerMusic(UUID.randomUUID(), "Sample", "Composer", UUID.randomUUID(),
                PlayerMusic.TimeSignature.FOUR_FOUR, 120, 4, 1, 2, List.of(new MusicNote(13, 8)), "");
        var published = new PublishedMusic(music, 8);
        var slot = new PlayerMusicShopGUI.Listing(published, published.getNotes());
        assertTrue(slot.canPreview(published));
        assertFalse(slot.canPreview(null));
        assertFalse(slot.canPreview(new PublishedMusic(music, 8)));

        published.setAvailable(false);
        assertFalse(slot.canPreview(published));
        published.setAvailable(true);
        published.setStatus(PublishedMusic.PublishedMusicStatus.PENDING);
        assertFalse(slot.canPreview(published));
        published.setStatus(PublishedMusic.PublishedMusicStatus.REJECTED);
        assertFalse(slot.canPreview(published));
        published.setStatus(PublishedMusic.PublishedMusicStatus.APPROVED);
        assertTrue(slot.canPreview(published));

        published.updateFromMusic(music);
        assertFalse(slot.canPreview(published));
        assertTrue(new PlayerMusicShopGUI.Listing(published, published.getNotes()).canPreview(published));
    }
}
