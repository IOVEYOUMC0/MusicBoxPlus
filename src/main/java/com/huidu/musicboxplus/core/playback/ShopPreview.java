package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.player.PlayerSongPlayer;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.AsyncTaskManager;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.scheduler.MbTask;
import com.huidu.musicboxplus.common.utils.scheduler.Scheduler;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.engine.PlaybackCursor;
import com.huidu.musicboxplus.core.player.NoteEmitter;
import com.huidu.musicboxplus.core.sound.StereoPan;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

// A shop sample never becomes the active player. Nothing goes through playlist transitions,
// recent history, the public speaker or the normal play/stop events.
public final class ShopPreview {
    private static final Map<PlayerWrapper, ShopPreview> sessions = new ConcurrentHashMap<>();

    private final PlayerWrapper wrapper;
    private final Player player;
    private final PlayerSongPlayer original;
    private final InventoryHolder shop;
    private final Object track;
    private final BooleanSupplier available;
    private volatile PlayerSongPlayer frozen;
    private volatile MbTask timer;

    private ShopPreview(PlayerWrapper wrapper, Player player, Object track, BooleanSupplier available) {
        this.wrapper = wrapper;
        this.player = player;
        this.original = wrapper.getActivePlayer();
        this.shop = player.getOpenInventory().getTopInventory().getHolder();
        this.track = track;
        this.available = available;
    }

    // Called on the buyer's entity thread. Only the arrangement is prepared off-thread.
    public static void toggle(PlayerWrapper wrapper, Object track, Supplier<CompiledSong> compile,
                              BooleanSupplier available) {
        ShopPreview previous = sessions.get(wrapper);
        if (previous != null && previous.finish(true) && previous.track == track) {
            return;
        }
        Player player = wrapper.getPlayer();
        if (player == null) return;
        ShopPreview preview = new ShopPreview(wrapper, player, track, available);
        if (!preview.valid()) {
            MessageUtils.send(player, Lang.SHOP_PREVIEW_FAILED);
            return;
        }
        sessions.put(wrapper, preview);
        AsyncTaskManager.runAsync(() -> {
            if (sessions.get(wrapper) == preview) {
                preview.ready(compile.get());
            }
        }, () -> preview.ready(null));
    }

    private boolean valid() {
        return player.isOnline() && shop != null && player.getOpenInventory().getTopInventory().getHolder() == shop
                && wrapper.getActivePlayer() == original && (original == null || !original.isDestroyed())
                && MusicBox.getInstance().isPlaybackModuleEnabled() && wrapper.canHearMusic()
                && available.getAsBoolean();
    }

    private void ready(CompiledSong song) {
        if (sessions.get(wrapper) != this) return;
        Scheduler.entity(player, () -> start(song), () -> finish(false));
    }

    private synchronized void start(CompiledSong song) {
        if (sessions.get(wrapper) != this) return;
        try {
            if (!valid() || song == null || song.totalNotes() == 0) {
                finish(true);
                MessageUtils.send(player, Lang.SHOP_PREVIEW_FAILED);
                return;
            }
            var config = MusicBox.getInstance().getConfigObject();
            SoundCategory category = category(config.getSoundCategory());
            boolean tenOctave = config.isEnable10octave();
            Sample sample = new Sample(song, System.nanoTime());
            timer = Scheduler.entityTimer(player, () -> play(sample, category, tenOctave), 1, 1);
            if (timer.isCancelled()) {
                finish(true);
                return;
            }
            frozen = freeze(original, wrapper.isSpeaker());
        } catch (RuntimeException ex) {
            finish(true);
            throw ex;
        }
    }

    private static SoundCategory category(String configured) {
        try {
            return SoundCategory.valueOf(configured.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return SoundCategory.RECORDS;
        }
    }

    private void play(Sample sample, SoundCategory category, boolean tenOctave) {
        if (sessions.get(wrapper) != this) return;
        try {
            if (!valid() || (original != null && !wrapper.isSpeaker() && original.isPlaying())) {
                finish(true);
                return;
            }
            int count = sample.advance(System.nanoTime());
            if (count > 0) {
                Location source = player.getEyeLocation();
                float volume = NoteEmitter.baseVolume(100, wrapper.getVolume(), 100);
                for (int i = 0; i < count; i++) {
                    NoteEmitter.emitTick(player, source, sample.cursor.song(), sample.cursor.firstEmittedTick() + i,
                            volume, category, tenOctave, StereoPan.DEFAULT_MAX_DISTANCE, StereoPan.DEFAULT_MAX_DISTANCE);
                }
            }
            if (sample.finished()) finish(true);
        } catch (RuntimeException ex) {
            finish(true);
            throw ex;
        }
    }

    // Compare-and-remove prevents a late compilation/retirement callback from cancelling a
    // replacement. Cancellation during logout never restarts the old playback clock.
    private synchronized boolean finish(boolean resumeOriginal) {
        if (!sessions.remove(wrapper, this)) return false;
        if (timer != null) timer.cancel();
        if (resumeOriginal) restore(frozen, wrapper.getActivePlayer());
        return true;
    }

    // Only the personal cursor we actually paused can be resumed. Speakers stay live for
    // other listeners and a previously paused player must remain paused.
    static PlayerSongPlayer freeze(PlayerSongPlayer original, boolean speaker) {
        if (original == null || speaker || !original.isPlaying()) return null;
        original.setPlaying(false);
        return original;
    }

    static void restore(PlayerSongPlayer frozen, PlayerSongPlayer active) {
        if (frozen != null && frozen == active && !frozen.isDestroyed() && frozen.isPaused()) {
            frozen.setPlaying(true);
        }
    }

    public static void close(PlayerWrapper wrapper, InventoryHolder holder) {
        ShopPreview current = sessions.get(wrapper);
        if (current != null && current.shop == holder) current.finish(true);
    }

    public static boolean stop(PlayerWrapper wrapper) {
        if (wrapper == null) return false;
        ShopPreview current = sessions.get(wrapper);
        return current != null && current.finish(true);
    }

    public static boolean cancel(PlayerWrapper wrapper) {
        ShopPreview current = sessions.get(wrapper);
        return current != null && current.finish(false);
    }

    public static boolean isPausedForSnapshot(PlayerWrapper wrapper) {
        PlayerSongPlayer active = wrapper.getActivePlayer();
        ShopPreview current = sessions.get(wrapper);
        return active != null && active.isPaused()
                && (current == null || current.frozen != active);
    }

    public static boolean isPreviewing(PlayerWrapper wrapper) {
        return sessions.containsKey(wrapper);
    }

    public static boolean isAudible(PlayerWrapper wrapper) {
        ShopPreview current = sessions.get(wrapper);
        return current != null && current.timer != null;
    }

    // Use elapsed wall time even on a lagging server. A timer waking past the deadline must
    // not emit a catch-up batch, and a short song gets to emit its final tick exactly once.
    static final class Sample {
        private static final long LIMIT_NANOS = 15_000_000_000L;
        private final PlaybackCursor cursor;
        private final long start;
        private long last;

        Sample(CompiledSong song, long now) {
            cursor = new PlaybackCursor(song);
            cursor.setPlaying(true);
            start = last = now;
        }

        int advance(long now) {
            long elapsed = now - last;
            last = now;
            return finished() ? 0 : cursor.advance(elapsed);
        }

        boolean finished() {
            return last - start >= LIMIT_NANOS || cursor.finished();
        }
    }
}
