package com.huidu.musicboxplus.core.playback;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.common.Permissions;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.AsyncTaskManager;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.scheduler.Scheduler;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.player.PlaybackSetup;
import com.huidu.musicboxplus.core.player.models.MusicBoxSongPlayerModel;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.logging.Level;

/** Reads and writes player data only on the entity thread. The catalog and NBS load run off-thread. */
public final class ResumePlaybackService {
    private static final class Keys {
        static final NamespacedKey ENABLED = new NamespacedKey(MusicBox.getInstance(), "resume_enabled");
        static final NamespacedKey SNAPSHOT = new NamespacedKey(MusicBox.getInstance(), "resume_snapshot");
    }

    private ResumePlaybackService() {}

    public static boolean isEnabled(Player player) {
        var data = player.getPersistentDataContainer();
        return data.has(Keys.ENABLED, PersistentDataType.BYTE)
                && Byte.valueOf((byte) 1).equals(data.get(Keys.ENABLED, PersistentDataType.BYTE));
    }

    public static void setEnabled(Player player, boolean enabled) {
        var data = player.getPersistentDataContainer();
        if (enabled) {
            data.set(Keys.ENABLED, PersistentDataType.BYTE, (byte) 1);
        } else {
            data.remove(Keys.ENABLED);
            data.remove(Keys.SNAPSHOT);
        }
    }

    static void onQuit(Player player, PlayerWrapper wrapper) {
        if (!isEnabled(player)) return;
        var data = player.getPersistentDataContainer();
        var active = wrapper.getActivePlayer();
        if (active == null || active.isDestroyed()) {
            // Disconnecting before join-time compilation finishes must leave the snapshot intact.
            if (wrapper.hasPlaybackRequest()) data.remove(Keys.SNAPSHOT);
            return;
        }
        data.remove(Keys.SNAPSHOT);
        if (!(active.getMusicBoxSong() instanceof MusicBoxSong song) || song.getFile() == null) return;
        try {
            PlaylistSnapshot playlist = PlaylistSnapshot.capture(active.getPlayList());
            if (playlist == null) return;
            var position = MusicBoxSongPlayerModel.positionOf(active);
            var saved = new ResumeSnapshot(System.currentTimeMillis(), playlist, position.lastTick(),
                    ShopPreview.isPausedForSnapshot(wrapper), wrapper.getPlaybackSpeedMultiplier(),
                    wrapper.getLoopMode(), position.loops());
            data.set(Keys.SNAPSHOT, PersistentDataType.BYTE_ARRAY, saved.encode());
        } catch (RuntimeException ex) {
            MusicBox.getInstance().getLogger().log(Level.WARNING, "Cannot save playback for " + player.getUniqueId(), ex);
        }
    }

    static void onJoin(Player player) {
        var plugin = MusicBox.getInstance();
        if (!plugin.isPlaybackModuleEnabled()) return;
        var data = player.getPersistentDataContainer();
        if (!isEnabled(player) || !player.hasPermission(Permissions.USE)
                || !data.has(Keys.SNAPSHOT, PersistentDataType.BYTE_ARRAY)) {
            AutoPlayService.onJoin(player);
            return;
        }
        var snapshot = ResumeSnapshot.decode(data.get(Keys.SNAPSHOT, PersistentDataType.BYTE_ARRAY),
                System.currentTimeMillis());
        if (snapshot.isEmpty()) {
            data.remove(Keys.SNAPSHOT);
            AutoPlayService.onJoin(player);
            return;
        }
        Scheduler.entityLater(player, () -> prepare(player, snapshot.get(), 30),
                Math.max(1, plugin.getConfigObject().getPlayDelayTicks()));
    }

    private static boolean eligible(Player player) {
        var plugin = MusicBox.getInstance();
        return player.isOnline() && !plugin.isShuttingDown() && plugin.isPlaybackModuleEnabled()
                && player.hasPermission(Permissions.USE) && isEnabled(player)
                && player.getPersistentDataContainer().has(Keys.SNAPSHOT, PersistentDataType.BYTE_ARRAY);
    }

    private static void prepare(Player player, ResumeSnapshot snapshot, int retries) {
        if (!eligible(player)) return;
        if (MusicBox.getInstance().isStartingUp() || !MusicBoxSongManager.isLoaded()) {
            if (retries > 0) Scheduler.entityLater(player, () -> prepare(player, snapshot, retries - 1), 20);
            return;
        }
        PlayerWrapper wrapper = PlayerWrapper.getInstance(player);
        if (!wrapper.canStartOnJoin()) return;
        AsyncTaskManager.runAsync(() -> {
            IPlayList list = snapshot.playlist().restore(hash -> MusicBoxSongManager.findSongByHash(hash)
                    .filter(song -> !song.shouldUseVanillaJukeboxPlayback()).orElse(null), snapshot.mode()).orElse(null);
            CompiledSong compiled = PlaybackSetup.compiledSongOf(list);
            Scheduler.entity(player, () -> start(player, wrapper, snapshot, list, compiled));
        }, () -> {
            // A saturated worker pool says nothing about the saved song. Keep the snapshot.
            if (retries > 0) Scheduler.entityLater(player, () -> prepare(player, snapshot, retries - 1), 20);
        });
    }

    private static void start(Player player, PlayerWrapper wrapper, ResumeSnapshot snapshot,
                              IPlayList list, CompiledSong compiled) {
        if (!eligible(player) || MusicBox.getInstance().isStartingUp()
                || PlayerWrapper.getInstanceOptional(player).orElse(null) != wrapper
                || !wrapper.canStartOnJoin()) return;
        if (list == null || compiled == null || compiled.totalNotes() == 0) {
            player.getPersistentDataContainer().remove(Keys.SNAPSHOT);
            AutoPlayService.onJoin(player);
            return;
        }
        int tick = snapshot.nextTick(list.getCurrent().getHash(), compiled.lengthTicks());
        wrapper.resumeOnJoin(list, tick, snapshot, () -> {
            player.getPersistentDataContainer().remove(Keys.SNAPSHOT);
            MessageUtils.send(player, Lang.RESUME_RESTORED);
        });
    }
}
