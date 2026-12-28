package com.huidu.musicboxplus.module.lifecycle;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.event.MusicBoxPlayerDestroyEvent.DestroyReason;
import com.huidu.musicboxplus.api.player.PlayerSongPlayer;
import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.playback.PlaylistSnapshot;
import com.huidu.musicboxplus.core.playback.ShopPreview;
import com.huidu.musicboxplus.core.player.models.MusicBoxSongPlayerModel;
import com.huidu.musicboxplus.core.player.models.MusicBoxSongPlayerModel.Position;
import com.huidu.musicboxplus.core.player.AbstractBlockPlayer;
import com.huidu.musicboxplus.module.jukebox.JukeboxPlayer;
import com.huidu.musicboxplus.module.sign.SignPlayer;
import com.huidu.musicboxplus.module.textdisplay.TextDisplayPlayer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static com.huidu.musicboxplus.core.playback.PlaylistSnapshot.restoredTick;

// Captures the live playback state (per-player radio/speaker players and block players such
// as signs and jukeboxes) before a plugin reload, tears the active players down, and
// restores them afterwards.
//
// Lives under module because it orchestrates module-owned player types (SignPlayer,
// JukeboxPlayer, TextDisplayPlayer); core must not know about them.
public final class ReloadPlaybackState {
    private final MusicBox plugin;

    public ReloadPlaybackState(MusicBox plugin) {
        this.plugin = plugin;
    }

    // Snapshot of everything that needs to survive a reload. Entity/block state is read on its
    // owner scheduler; the global reload path must never synchronously read it on Folia.
    public CompletableFuture<Snapshot> captureAsync() {
        List<PlayerPlaybackSnapshot> playerSnapshots = java.util.Collections.synchronizedList(new ArrayList<>());
        List<BlockPlaybackSnapshot> blockSnapshots = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        List<AbstractBlockPlayer> blockPlayers = new ArrayList<>(AbstractBlockPlayer.getAll());
        int taskCount = players.size();
        for (AbstractBlockPlayer player : blockPlayers) {
            if (player != null && player.getLocation() != null && player.getLocation().getWorld() != null
                    && (player instanceof SignPlayer || player instanceof JukeboxPlayer)) {
                taskCount++;
            }
        }
        CompletableFuture<Snapshot> result = new CompletableFuture<>();
        if (taskCount == 0) {
            result.complete(new Snapshot(List.of(), List.of()));
            return result;
        }
        AtomicInteger remaining = new AtomicInteger(taskCount);
        Runnable completeOne = () -> {
            if (remaining.decrementAndGet() == 0) {
                result.complete(new Snapshot(List.copyOf(playerSnapshots), List.copyOf(blockSnapshots)));
            }
        };

        for (Player player : players) {
            try {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.entity(player, () -> {
                    try {
                        Optional<PlayerWrapper> wrapperOptional = PlayerWrapper.getInstanceOptional(player);
                        if (wrapperOptional.isEmpty()) {
                            return;
                        }
                        PlayerWrapper wrapper = wrapperOptional.get();
                        PlayerSongPlayer activePlayer = wrapper.getActivePlayer();
                        if (activePlayer == null || activePlayer.isDestroyed() || activePlayer.getMusicBoxSong() == null) {
                            return;
                        }
                        PlaylistSnapshot playlistSnapshot = PlaylistSnapshot.capture(activePlayer.getPlayList());
                        if (playlistSnapshot != null) {
                            playerSnapshots.add(new PlayerPlaybackSnapshot(
                                player.getUniqueId(), playlistSnapshot, MusicBoxSongPlayerModel.positionOf(activePlayer),
                                ShopPreview.isPausedForSnapshot(wrapper),
                                wrapper.isSpeaker(), wrapper.isSilent(), wrapper.getLoopMode(),
                                wrapper.getPlaybackSpeedMultiplier()));
                        }
                    } finally {
                        completeOne.run();
                    }
                }, completeOne);
            } catch (RuntimeException ignored) {
                completeOne.run();
            }
        }

        for (AbstractBlockPlayer player : blockPlayers) {
            if (player == null || player.getLocation() == null
                    || player.getLocation().getWorld() == null
                    || (!(player instanceof SignPlayer) && !(player instanceof JukeboxPlayer))) {
                continue;
            }
            Location location = player.getLocation();
            try {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.region(location, () -> {
                    try {
                        if (!player.isDestroyed()) {
                            if (player instanceof SignPlayer signPlayer) {
                                blockSnapshots.add(new BlockPlaybackSnapshot(BlockPlaybackType.SIGN, location,
                                        getCurrentSongHash(player), MusicBoxSongPlayerModel.positionOf(player), signPlayer.getOwnerUuid(),
                                        player.isPaused()));
                            } else {
                                blockSnapshots.add(new BlockPlaybackSnapshot(BlockPlaybackType.JUKEBOX, location,
                                        getCurrentSongHash(player), MusicBoxSongPlayerModel.positionOf(player), null, player.isPaused()));
                            }
                        }
                    } finally {
                        completeOne.run();
                    }
                });
            } catch (RuntimeException ignored) {
                completeOne.run();
            }
        }
        return result;
    }

    // Destroys all active block players and clears player wrappers ahead of a reload.
    public void stopPlayers() {
        // The sampler's period is derived from the config value a reload may have just changed, and
        // it is only read when the sampler is armed. Stopping it here lets the first rebuilt
        // RangePlayerModel re-arm it with the new value.
        com.huidu.musicboxplus.core.player.PlayerPositionSnapshot.stop();
        for (AbstractBlockPlayer player : new ArrayList<>(AbstractBlockPlayer.getAll())) {
            // Text players are tracked by name in TextDisplayPlayerManager, so they need no
            // block re-read to be rebuilt, and BlockPlaybackSnapshot cannot hold their
            // multi-song playlist or display options. Leave them running; ModuleRuntimeSync
            // cleans them up if the module gets disabled.
            if (player instanceof TextDisplayPlayer) {
                continue;
            }
            if (player instanceof SignPlayer) {
                ((SignPlayer) player).destroyWithoutSaving();
            } else {
                player.destroy(DestroyReason.RELOAD);
            }
        }
        PlayerWrapper.clearAll();
    }

    public void restore(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }

        for (BlockPlaybackSnapshot blockSnapshot : snapshot.blockSnapshots()) {
            if ((blockSnapshot.type() == BlockPlaybackType.SIGN && !plugin.isSignsModuleEnabled())
                    || (blockSnapshot.type() == BlockPlaybackType.JUKEBOX && !plugin.isJukeboxModuleEnabled())) {
                continue;
            }
            Location location = blockSnapshot.location();
            if (location == null || location.getWorld() == null) {
                continue;
            }
            // Each block may live in a different region and this runs on the global
            // region thread, so hop onto the block's own region before reading its
            // state and (re)creating the sign/jukebox player.
            com.huidu.musicboxplus.common.utils.scheduler.Scheduler.region(location, () -> {
                location.getChunk().load();
                BlockState state = location.getBlock().getState();
                switch (blockSnapshot.type()) {
                    case SIGN:
                        if (state instanceof Sign sign && SignPlayer.isPlayerSign(sign)) {
                            SignPlayer.createSignWithOwner(sign, blockSnapshot.ownerUuid(),
                                    blockSnapshot.songHash(),
                                    restored -> restoreBlockPlayerState(restored, blockSnapshot));
                        }
                        break;
                    case JUKEBOX:
                        if (state instanceof Jukebox jukebox) {
                            JukeboxPlayer.createNew(jukebox, restored -> restoreBlockPlayerState(restored, blockSnapshot));
                        }
                        break;
                    default:
                        break;
                }
            });
        }

        if (!plugin.isPlaybackModuleEnabled()) {
            return;
        }
        for (PlayerPlaybackSnapshot playerSnapshot : snapshot.playerSnapshots()) {
            Player player = Bukkit.getPlayer(playerSnapshot.playerId());
            if (player == null) {
                continue;
            }
            playerSnapshot.playlist().restore(playerSnapshot.loopMode()).ifPresent(playlist -> {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.entity(player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    PlayerWrapper wrapper = PlayerWrapper.getInstance(player);
                    wrapper.setSilent(playerSnapshot.silent());
                    wrapper.setLoopMode(playerSnapshot.loopMode());
                    wrapper.restorePlaybackMode(playerSnapshot.speaker());
                    wrapper.setPlaybackSpeedMultiplier(playerSnapshot.speed());
                    int tick = restoredTick(playerSnapshot.playlist().playingHash(),
                            playlist.getCurrent().getHash(), playerSnapshot.position().lastTick());
                    wrapper.play(playlist, tick, () -> {
                        if (playerSnapshot.playlist().playingHash() == playlist.getCurrent().getHash()) {
                            MusicBoxSongPlayerModel.restoreNbsLoops(wrapper.getActivePlayer(), playerSnapshot.position().loops());
                        }
                        if (playerSnapshot.paused() && wrapper.getActivePlayer() != null) {
                            wrapper.getActivePlayer().setPlaying(false);
                        }
                    });
                });
            });
        }
    }

    private Integer getCurrentSongHash(AbstractBlockPlayer player) {
        return player.getPlayList() != null && player.getPlayList().getCurrent() != null
            ? player.getPlayList().getCurrent().getHash()
            : null;
    }

    // Invoked by the factory on the block's region as soon as its arrangement is ready.
    // A changed disc or removed playlist entry must start with its own playback state.
    private void restoreBlockPlayerState(AbstractBlockPlayer restored, BlockPlaybackSnapshot snapshot) {
        Integer current = getCurrentSongHash(restored);
        if (current == null || !current.equals(snapshot.songHash()) || restored.isDestroyed()) {
            return;
        }
        MusicBoxSongPlayerModel.restoreNbsLoops(restored, snapshot.position().loops());
        restored.setTick(restoredTick(snapshot.songHash(), current, snapshot.position().lastTick()));
        if (snapshot.paused()) {
            restored.pause();
        }
    }

    public record Snapshot(List<PlayerPlaybackSnapshot> playerSnapshots,
                           List<BlockPlaybackSnapshot> blockSnapshots) {
    }

    private record PlayerPlaybackSnapshot(UUID playerId, PlaylistSnapshot playlist, Position position, boolean paused,
                                          boolean speaker, boolean silent, LoopMode loopMode, float speed) {
    }

    // ownerUuid rides along because SignPlayer.isOwnerOrAdmin treats a null owner as "everyone
    // owns this". Recreating a captured sign through createSign (owner null) therefore handed the
    // destroy button, the protect toggle and song switching to every player on the server.
    //
    // paused does too: restoring a paused jukebox as playing made a silent disc start over on
    // /musicboxplus reload. The restore rebuilds a playing player, so the state has to be re-applied.
    private record BlockPlaybackSnapshot(BlockPlaybackType type, Location location, Integer songHash, Position position,
                                         UUID ownerUuid, boolean paused) {
    }

    private enum BlockPlaybackType {
        SIGN,
        JUKEBOX
    }
}
