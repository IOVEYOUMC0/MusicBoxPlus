package com.huidu.musicboxplus.module.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Separate from player-created listings, which also track copies and author payouts. */
record DiscReceipt(Path directory, UUID id, UUID buyer, List<Integer> songs, Logger logger) {
    boolean append(DiscCheckout.Result result) {
        String line = Instant.now() + " " + result.phase() + " buyer=" + buyer
                + " total=" + result.total() + " refund=" + result.refund()
                + " delivered=" + result.delivered() + " orderedSongIds=" + songs;
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(id + ".log"), line + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return true;
        } catch (IOException | RuntimeException failure) {
            // A lost final receipt must not cause a second withdrawal or refund.
            logger.log(Level.SEVERE, "Could not record catalog purchase " + id + " " + line, failure);
            return false;
        }
    }
}
