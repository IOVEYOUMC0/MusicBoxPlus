package com.huidu.musicboxplus.core.song;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SubstringSearchTest {
    private record Fixture(UUID getUniqueId, String getName) implements PlayerMusicSource {
        public String getAuthor() { return "test"; }
        public int getBpm() { return 120; }
        public int getBeatSubdivision() { return 4; }
        public int getMaxTick() { return 4; }
    }

    @Test
    void exactMatchesDoNotHideSubstringsEvenWithLimitedIndexCapacity() {
        var songs = List.of("勇者", "孤勇者", "Sun", "Sunrise", "Evening").stream()
                .map(name -> MusicBoxSong.fromPlayerMusic(new Fixture(UUID.randomUUID(), name))).toList();
        songs.getLast().addAlias("Sunset");
        for (int limit : List.of(1, 100)) {
            var index = MusicBoxSongManager.buildKeywordIndex(songs, limit, 200);
            var catalog = new CatalogSnapshot<MusicBoxSongContainer, MusicBoxSong>(null, songs, Map.of(),
                    Map.of(), Map.of(), index, 10);
            for (String text : List.of("勇者", "SUN", "Sunri", "勇", "absent")) {
                var results = MusicBoxSongManager.searchWithIndex(catalog, MusicBoxSongManager.SearchQuery.parse(text), 20);
                assertEquals(new HashSet<>(songs.stream().filter(song -> song.matchesSearch(text)).toList()),
                        new HashSet<>(results), text);
            }
        }
    }
}
