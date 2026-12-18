package com.huidu.musicboxplus.core.playback;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Small ordering helper for merging songs played during an asynchronous history load. */
final class RecentSongHistory {

    private RecentSongHistory() {
    }

    static List<Integer> mergeNewestFirst(List<Integer> current, List<Integer> persisted, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        LinkedHashSet<Integer> merged = new LinkedHashSet<>();
        addUpToLimit(merged, current, limit);
        addUpToLimit(merged, persisted, limit);
        return new ArrayList<>(merged);
    }

    private static void addUpToLimit(LinkedHashSet<Integer> merged, List<Integer> songs, int limit) {
        if (songs == null || merged.size() >= limit) {
            return;
        }
        for (Integer song : songs) {
            if (song != null) {
                merged.add(song);
                if (merged.size() >= limit) {
                    return;
                }
            }
        }
    }
}
