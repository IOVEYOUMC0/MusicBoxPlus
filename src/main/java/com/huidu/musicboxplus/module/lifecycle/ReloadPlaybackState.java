package com.huidu.musicboxplus.module.lifecycle;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.event.MusicBoxPlayerDestroyEvent.DestroyReason;
import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.player.PlayerSongPlayer;
import com.huidu.musicboxplus.api.player.loop.LoopMode;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.player.AbstractBlockPlayer;
import com.huidu.musicboxplus.core.player.playlist.ListPlaylist;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;
import com.huidu.musicboxplus.core.player.playlist.SingletonPlayList;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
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
                        PlayerPlaylistSnapshot playlistSnapshot = snapshotPlayerPlaylist(activePlayer.getPlayList());
                        if (playlistSnapshot != null) {
                            playerSnapshots.add(new PlayerPlaybackSnapshot(
                                player.getUniqueId(), playlistSnapshot, activePlayer.getTick(), activePlayer.isPaused(),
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
                                        getCurrentSongHash(player), player.getTick(), signPlayer.getOwnerUuid(),
                                        player.isPaused()));
                            } else {
                                blockSnapshots.add(new BlockPlaybackSnapshot(BlockPlaybackType.JUKEBOX, location,
                                        getCurrentSongHash(player), player.getTick(), null, player.isPaused()));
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
                                    blockSnapshot.songHash() == -1 ? null : blockSnapshot.songHash(),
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
            restorePlayerPlaylist(playerSnapshot.playlist()).ifPresent(playlist -> {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.entity(player, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    PlayerWrapper wrapper = PlayerWrapper.getInstance(player);
                    wrapper.setSilent(playerSnapshot.silent());
                    wrapper.setLoopMode(playerSnapshot.loopMode());
                    if (wrapper.isSpeaker() != playerSnapshot.speaker()) {
                        wrapper.switchMode();
                    }
                    wrapper.setPlaybackSpeedMultiplier(playerSnapshot.speed());
                    int tick = restoredTick(playerSnapshot.playlist().playingHash(),
                            playlist.getCurrent().getHash(), playerSnapshot.tick());
                    wrapper.play(playlist, tick, () -> {
                        if (playerSnapshot.paused() && wrapper.getActivePlayer() != null) {
                            wrapper.getActivePlayer().pause();
                        }
                    });
                });
            });
        }
    }

    private PlayerPlaylistSnapshot snapshotPlayerPlaylist(IPlayList playList) {
        if (playList == null || playList.getCurrent() == null) {
            return null;
        }
        if (playList instanceof QueuedPlaylist queue) {
            PlayerPlaylistSnapshot source = snapshotPlayerPlaylist(queue.source());
            if (source != null) {
                return new PlayerPlaylistSnapshot(source.type(), source.songHashes(), source.currentIndex(),
                        source.hasEnd(), queue.pending().stream().map(song -> song.getHash()).toList(),
                        queue.queuedCurrent() == null ? null : queue.queuedCurrent().getHash());
            }
        }
        if (playList instanceof SingletonPlayList singletonPlayList) {
            return new PlayerPlaylistSnapshot(
                PlayerPlaylistType.SINGLETON,
                List.of(singletonPlayList.getSong().getHash()),
                0,
                false
            );
        }
        if (playList instanceof ListPlaylist listPlaylist) {
            List<Integer> hashes = listPlaylist.getSongsSnapshot().stream().map(MusicBoxSong::getHash).toList();
            return new PlayerPlaylistSnapshot(
                PlayerPlaylistType.LIST,
                hashes,
                listPlaylist.getCurrentIndex(),
                listPlaylist.hasEnd()
            );
        }
        return new PlayerPlaylistSnapshot(
            PlayerPlaylistType.SINGLETON,
            List.of(playList.getCurrent().getHash()),
            0,
            false
        );
    }

    private Optional<IPlayList> restorePlayerPlaylist(PlayerPlaylistSnapshot snapshot) {
        if (snapshot == null || snapshot.songHashes() == null || snapshot.songHashes().isEmpty()) {
            return Optional.empty();
        }
        List<MusicBoxSong> songs = snapshot.songHashes().stream()
            .map(MusicBoxSongManager::findSongByHash)
            .flatMap(Optional::stream)
            .toList();
        if (songs.isEmpty()) {
            return Optional.empty();
        }
        IPlayList source;
        if (snapshot.type() == PlayerPlaylistType.LIST && songs.size() > 1) {
            ListPlaylist playlist = new ListPlaylist(songs, snapshot.hasEnd());
            List<Integer> restoredHashes = songs.stream().map(MusicBoxSong::getHash).toList();
            int index = chooseRestoredPlaylistIndex(snapshot.songHashes(), snapshot.currentIndex(), restoredHashes);
            for (int i = 0; i < index; i++) playlist.next();
            source = playlist;
        } else {
            source = new SingletonPlayList(songs.get(0));
        }
        if (snapshot.queued().isEmpty() && snapshot.queuedCurrent() == null) {
            return Optional.of(source);
        }
        QueuedPlaylist queue = new QueuedPlaylist(source);
        for (int hash : snapshot.queued()) {
            MusicBoxSongManager.findSongByHash(hash).ifPresent(song -> queue.enqueue(song, false));
        }
        if (snapshot.queuedCurrent() != null) {
            MusicBoxSongManager.findSongByHash(snapshot.queuedCurrent()).ifPresent(queue::restoreCurrent);
        }
        return Optional.of(queue);
    }

    static int restoredTick(int savedHash, int restoredHash, int lastTick) {
        // seek() emits its argument on the next clock pulse. The saved tick has already played.
        return savedHash == restoredHash ? Math.max(0, lastTick + 1) : 0;
    }

    static int chooseRestoredPlaylistIndex(List<Integer> original, int current, List<Integer> restored) {
        // Restored is an ordered subsequence. Count surviving predecessors so duplicates retain
        // their position. If the current song was removed this chooses the next one, or the last.
        int index = 0;
        for (int i = 0; i < Math.min(current, original.size()) && index < restored.size(); i++) {
            if (original.get(i).equals(restored.get(index))) {
                index++;
            }
        }
        return Math.max(0, Math.min(index, restored.size() - 1));
    }

    private int getCurrentSongHash(AbstractBlockPlayer player) {
        return player.getPlayList() != null && player.getPlayList().getCurrent() != null
            ? player.getPlayList().getCurrent().getHash()
            : -1;
    }

    // Invoked by the factory on the block's region as soon as its arrangement is ready.
    // A changed disc or removed playlist entry must start with its own playback state.
    private void restoreBlockPlayerState(AbstractBlockPlayer restored, BlockPlaybackSnapshot snapshot) {
        int current = getCurrentSongHash(restored);
        if (current == -1 || current != snapshot.songHash() || restored.isDestroyed()) {
            return;
        }
        restored.setTick(restoredTick(snapshot.songHash(), current, snapshot.tick()));
        if (snapshot.paused()) {
            restored.pause();
        }
    }

    public record Snapshot(List<PlayerPlaybackSnapshot> playerSnapshots,
                           List<BlockPlaybackSnapshot> blockSnapshots) {
    }

    private record PlayerPlaybackSnapshot(UUID playerId, PlayerPlaylistSnapshot playlist, int tick, boolean paused,
                                          boolean speaker, boolean silent, LoopMode loopMode, float speed) {
    }

    private record PlayerPlaylistSnapshot(PlayerPlaylistType type, List<Integer> songHashes, int currentIndex,
                                          boolean hasEnd, List<Integer> queued, Integer queuedCurrent) {
        int playingHash() {
            return queuedCurrent != null ? queuedCurrent
                    : songHashes.get(Math.max(0, Math.min(currentIndex, songHashes.size() - 1)));
        }

        private PlayerPlaylistSnapshot(PlayerPlaylistType type, List<Integer> songHashes, int currentIndex, boolean hasEnd) {
            this(type, songHashes, currentIndex, hasEnd, List.of(), null);
        }
    }

    // ownerUuid rides along because SignPlayer.isOwnerOrAdmin treats a null owner as "everyone
    // owns this". Recreating a captured sign through createSign (owner null) therefore handed the
    // destroy button, the protect toggle and song switching to every player on the server.
    //
    // paused does too: restoring a paused jukebox as playing made a silent disc start over on
    // /musicboxplus reload. The restore rebuilds a playing player, so the state has to be re-applied.
    private record BlockPlaybackSnapshot(BlockPlaybackType type, Location location, int songHash, int tick,
                                         java.util.UUID ownerUuid, boolean paused) {
    }

    private enum BlockPlaybackType {
        SIGN,
        JUKEBOX
    }

    private enum PlayerPlaylistType {
        SINGLETON,
        LIST
    }
}
