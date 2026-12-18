package com.huidu.musicboxplus.core.player;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.event.MusicBoxPlaybackStartEvent;
import com.huidu.musicboxplus.api.event.MusicBoxPlayerDestroyEvent;
import com.huidu.musicboxplus.api.event.MusicBoxPlayerDestroyEvent.DestroyReason;
import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.player.MusicBoxSongPlayer;
import com.huidu.musicboxplus.api.player.PositionPlayer;
import com.huidu.musicboxplus.core.db.DatabaseLoader;
import com.huidu.musicboxplus.common.utils.BukkitUtils;
import com.huidu.musicboxplus.common.utils.LocationKey;
import com.huidu.musicboxplus.common.utils.SignUtils;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.player.models.MusicBoxSongPlayerModel;
import com.huidu.musicboxplus.core.player.models.RangePlayerModel;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("unchecked")
public abstract class AbstractBlockPlayer
extends AbstractEnginePlayer
implements PositionPlayer {
    private static final Logger logger = LoggerFactory.getLogger(AbstractBlockPlayer.class);
    private static final Map<LocationKey, AbstractBlockPlayer> players = new ConcurrentHashMap<LocationKey, AbstractBlockPlayer>();
    private static final Map<ChunkKey, Set<AbstractBlockPlayer>> playersByChunk = new ConcurrentHashMap<>();
    private static final Map<LocationKey, AbstractBlockPlayer> infoSignIndex = new ConcurrentHashMap<>();
    private static final long CLEANUP_INTERVAL_TICKS = 6000L;
    private static volatile boolean listenerRegistered = false;
    private static volatile boolean cleanupTaskRegistered = false;
    private static Listener worldUnloadListener;
    private static com.huidu.musicboxplus.common.utils.scheduler.MbTask cleanupTask;

    // Playback arrangement for this player's song, resolved once on construction. A block
    // player exists for exactly one song -- the next track gets a new player -- so this never
    // changes, and repeat-one replays the same arrangement.
    //
    // Speed does not affect it: the speed-adjusted Song shares its layers and notes with the
    // base song and differs only in tempo, so a given tick holds the same notes either way.
    private volatile CompiledSong compiledSong;

    // Guards the one-shot playback-start announcement.
    private volatile boolean startAnnounced;

    // Where the sound comes from. Held here now that the block player no longer inherits a
    // position from a base class.
    private volatile Location targetLocation;


    public static void registerWorldUnloadListener() {
        if (!listenerRegistered) {
            listenerRegistered = true;
            worldUnloadListener = new WorldUnloadListener();
            org.bukkit.Bukkit.getPluginManager().registerEvents(worldUnloadListener, JavaPlugin.getPlugin(MusicBox.class));
        }
        startCleanupTask();
    }

    private static void startCleanupTask() {
        if (cleanupTaskRegistered) {
            return;
        }
        cleanupTaskRegistered = true;
        // Global scheduler: performCleanup only iterates the registry and reads stored
        // Location references (no chunk/world access), so it is safe on the global region
        // thread. Any player it decides to destroy routes its own world-touching work to
        // the correct region internally (see destroy()).
        cleanupTask = com.huidu.musicboxplus.common.utils.scheduler.Scheduler.globalTimer(
            AbstractBlockPlayer::performCleanup,
            CLEANUP_INTERVAL_TICKS,
            CLEANUP_INTERVAL_TICKS
        );
        logger.info("BlockPlayer cleanup task started (interval: {} ticks)", CLEANUP_INTERVAL_TICKS);
    }

    private static void performCleanup() {
        int removedCount = 0;
        Iterator<Map.Entry<LocationKey, AbstractBlockPlayer>> iterator = players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<LocationKey, AbstractBlockPlayer> entry = iterator.next();
            AbstractBlockPlayer player = entry.getValue();
            if (player.isDestroyed()) {
                iterator.remove();
                unindexChunk(player);
                Location infoSign = player.getInfoSign();
                if (infoSign != null) {
                    infoSignIndex.remove(new LocationKey(infoSign));
                }
                removedCount++;
                continue;
            }
            Location loc = player.getLocation();
            World locWorld = loc == null ? null : loc.getWorld();
            String reason;
            if (locWorld == null) {
                reason = "invalid location";
            } else if (locWorld.getName() == null) {
                reason = "invalid world name";
            } else {
                continue;
            }
            logger.debug("Removing block player with {}", reason);
            // Drop indexes before destroy() so a throwing destroy can't leave stale entries.
            iterator.remove();
            unindexChunk(player);
            try {
                player.destroy(DestroyReason.BLOCK_GONE);
            } catch (Exception e) {
                logger.warn("Error destroying invalid block player during cleanup", e);
            }
            removedCount++;
        }
        if (removedCount > 0) {
            logger.debug("Cleanup removed {} invalid block players, {} remaining", removedCount, players.size());
        }
    }

    public static void shutdown() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        cleanupTaskRegistered = false;
        if (worldUnloadListener != null) {
            HandlerList.unregisterAll(worldUnloadListener);
            worldUnloadListener = null;
        }
        listenerRegistered = false;
        for (AbstractBlockPlayer player : players.values()) {
            if (!player.isDestroyed()) {
                player.destroy(DestroyReason.SHUTDOWN);
            }
        }
        players.clear();
        playersByChunk.clear();
        infoSignIndex.clear();
        logger.info("BlockPlayer shutdown complete");
    }

    private static class WorldUnloadListener implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onWorldUnload(WorldUnloadEvent event) {
            cleanupWorld(event.getWorld());
        }
    }

    public static void cleanupWorld(World world) {
        if (world == null) {
            return;
        }
        Iterator<Map.Entry<LocationKey, AbstractBlockPlayer>> iterator = players.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<LocationKey, AbstractBlockPlayer> entry = iterator.next();
            AbstractBlockPlayer player = entry.getValue();
            Location loc = player.getLocation();
            if (loc != null && loc.getWorld() != null && loc.getWorld().equals(world)) {
                logger.debug("Cleaning up block player at {} due to world unload", loc);
                // Remove from indexes FIRST so a throwing destroy() can't leave stale entries.
                iterator.remove();
                unindexChunk(player);
                Location infoSign = player.getInfoSign();
                if (infoSign != null) {
                    infoSignIndex.remove(new LocationKey(infoSign));
                }
                try {
                    player.destroy(DestroyReason.WORLD_UNLOAD);
                } catch (Exception e) {
                    logger.warn("Error destroying block player during world unload", e);
                }
            }
        }
    }

    private final MusicBoxSongPlayerModel musicBoxModel;
    private final RangePlayerModel rangePlayerModel;
    private final LocationKey locationKey;
    private final ChunkKey chunkKey;
    // Written on the playback thread (playTick), read on the main thread
    // (control-panel progress, speed adjust, reload snapshot) -> volatile for visibility.
    // Always updated via advanceCurrentTick(int) so the value is monotonically non-decreasing
    // within a song (a song loop reset is detected by "new tick near 0, previous near end").
    // This shields GUI/PAPI readers from any out-of-order playTick calls the API might make
    // (e.g. a stale catch-up slice arriving after a later one).
    private volatile boolean destroyed = false;
    // Per-block region tick. Replaces the old single server-wide PlayerManager loop so the
    // range/auto-destroy work (which reads World#getNearbyPlayers at the block) runs on the
    // region that owns this block. On regular Paper this is just the main thread.
    private com.huidu.musicboxplus.common.utils.scheduler.MbTask tickTask;

    private record ChunkKey(String worldName, int x, int z) {
        private static ChunkKey from(Location location) {
            if (location == null || location.getWorld() == null) {
                return null;
            }
            return new ChunkKey(location.getWorld().getName(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
        }

        private static ChunkKey of(World world, int x, int z) {
            if (world == null) {
                return null;
            }
            return new ChunkKey(world.getName(), x, z);
        }
    }

    private static void indexChunk(AbstractBlockPlayer player) {
        ChunkKey key = player.chunkKey;
        if (key != null) {
            playersByChunk.computeIfAbsent(key, ignored -> ConcurrentHashMap.newKeySet()).add(player);
        }
    }

    private static void unindexChunk(AbstractBlockPlayer player) {
        ChunkKey key = player.chunkKey;
        if (key == null) {
            return;
        }
        Set<AbstractBlockPlayer> indexed = playersByChunk.get(key);
        if (indexed == null) {
            return;
        }
        indexed.remove(player);
        if (indexed.isEmpty()) {
            playersByChunk.remove(key, indexed);
        }
    }

    private static org.bukkit.SoundCategory resolveSoundCategory(String configValue) {
        try {
            return org.bukkit.SoundCategory.valueOf(configValue.toUpperCase());
        } catch (IllegalArgumentException e) {
            return org.bukkit.SoundCategory.RECORDS;
        }
    }


    public static Collection<AbstractBlockPlayer> getAll() {
        return players.values();
    }


    public AbstractBlockPlayer(IPlayList list, Location location, int range, float speedMultiplier) {
        super(PlaybackSetup.compiledSongOf(list));
        this.setEnable10Octave(MusicBox.getInstance().getConfigObject().isEnable10octave());
        this.setRange(range);
        this.soundCategory = resolveSoundCategory(MusicBox.getInstance().getConfigObject().getSoundCategory());
        Location centered = BukkitUtils.centerBlock(location);
        this.setTargetLocation(centered);
        this.locationKey = new LocationKey(centered);
        this.chunkKey = ChunkKey.from(centered);
        AbstractBlockPlayer oldBlock = players.get(this.locationKey);
        if (oldBlock != null) {
            oldBlock.musicBoxModel.setNextCreated(true);
            // Handover, not termination: this player is about to take over the same location.
            // REPLACED must be passed explicitly, or downstream plugins read it as "playback
            // finished" and tear down their own visuals -- a speed change takes this path
            // without firing SongChangeEvent, so nothing would ever rebuild them.
            oldBlock.destroy(DestroyReason.REPLACED);
        }
        this.musicBoxModel = new MusicBoxSongPlayerModel(this, list, this::runNextSong);
        this.musicBoxModel.setPlaybackSpeedMultiplier(speedMultiplier);
        // The speed must be pushed into the playback cursor, or the GUI shows the new speed while
        // playback keeps running at the old one.
        this.setPlaybackSpeed(this.musicBoxModel.getPlaybackSpeedMultiplier());
        this.musicBoxModel.setOwnerPlayer(this);
        this.rangePlayerModel = new RangePlayerModel(this.musicBoxModel);
        int autoDestroySeconds = MusicBox.getInstance().getConfigObject().getAutoDestroy();
        if (autoDestroySeconds > 0) {
            this.rangePlayerModel.setAutoDestroyMillis(autoDestroySeconds * 1000);
        }
        this.loadStoredVolume();
        // Already resolved by the super constructor and held on the cursor; resolving it a
        // second time re-entered the song's monitor for a value we have.
        this.compiledSong = getSong();
        // Build the next song's arrangement now, off-thread. The automatic transition at the end
        // of this one runs on the playback dispatch thread and constructs the successor inline,
        // so anything left uncompiled by then would stall it mid-song.
        PlaybackSetup.prefetchNext(list);
        this.setPlaying(true);
        // A block player is stationary and all of tick()'s work is wall-clock throttled: range
        // refresh (~1s), cache flush (~5s), sign/jukebox block checks (~5s). Pace the timer to the
        // range-refresh cadence instead of firing every server tick (20Hz) to do ~1Hz of work.
        long blockTickPeriod = Math.max(1L, this.rangePlayerModel.getRangeRefreshIntervalMillis() / 50L);
        // Initial delay of one tick, not blockTickPeriod: the coarse pacing is about how often
        // the range is rescanned, but the FIRST scan has to happen immediately or nobody is in
        // playerList while the cursor already advances, and the song's opening is played to no one.
        this.tickTask = com.huidu.musicboxplus.common.utils.scheduler.Scheduler.regionTimer(centered, this::tick, 1L, blockTickPeriod);
        // One tick later, independent of the tick task's coarse period: a player torn down before
        // its first tick would otherwise never announce that it started at all.
        com.huidu.musicboxplus.common.utils.scheduler.Scheduler.regionLater(centered, this::announceStartOnce, 1L);
        // Register last: every field above (musicBoxModel, rangePlayerModel, tickTask, ...) must
        // be finalised before this instance is visible to performCleanup / shutdown, which can
        // destroy a registered player and read those fields. Registering mid-constructor left a
        // half-initialised entry reachable between players.put and the model assignment.
        players.put(this.locationKey, this);
        indexChunk(this);
        // Register last: activePlayers is read by PlayerManager.shutdown()/getActivePlayers(),
        // which may destroy a registered player and dereference these fields, so this must not
        // run until every field above (musicBoxModel, rangePlayerModel, tickTask, ...) is set.
        PlayerManager.registerPlayer(this);
    }

    public static <T extends AbstractBlockPlayer> T findByLocation(Location location) {
        return (T)players.get(new LocationKey(location));
    }

    public static Set<? extends AbstractBlockPlayer> findByChunk(World world, int x, int z) {
        ChunkKey key = ChunkKey.of(world, x, z);
        if (key == null) {
            return Set.of();
        }
        Set<AbstractBlockPlayer> indexed = playersByChunk.get(key);
        if (indexed == null || indexed.isEmpty()) {
            return Set.of();
        }
        // Copy into a fresh set so callers (e.g. ChunkUnloadEvent → destroy() each) can
        // mutate the index via unindexChunk without ConcurrentModificationException, and
        // skip the Stream/Collectors allocation on a per-chunk event hot path.
        HashSet<AbstractBlockPlayer> result = new HashSet<>(indexed.size());
        for (AbstractBlockPlayer player : indexed) {
            if (!player.isDestroyed()) {
                result.add(player);
            }
        }
        return result;
    }

    protected abstract Location getInfoSign();

    public void tick() {
        if (destroyed) {
            return;
        }
        announceStartOnce();
        if (rangePlayerModel != null) {
            rangePlayerModel.tick();
        }
    }

    // Announced from the first tick rather than the constructor: a subclass has not finished
    // initialising while its superclass constructor runs, so handing this out there would give
    // listeners a half-built player.
    private void announceStartOnce() {
        if (startAnnounced || destroyed) {
            return;
        }
        startAnnounced = true;
        try {
            Bukkit.getPluginManager().callEvent(new MusicBoxPlaybackStartEvent(this));
        } catch (Exception ex) {
            logger.debug("Exception dispatching MusicBoxPlaybackStartEvent: {}", ex.getMessage());
        }
    }

    protected abstract MusicBoxSongPlayer runNextSong(IPlayList playlist);

    public static <T extends AbstractBlockPlayer> Optional<T> findByInfoSign(Location location) {
        LocationKey key = new LocationKey(location);
        AbstractBlockPlayer cached = infoSignIndex.get(key);
        if (cached != null && !cached.isDestroyed()) return Optional.of((T) cached);

        // Only the block players that could own this sign, not the whole registry.
        //
        // This used to walk every block player and compare getInfoSign(), and the negative result was
        // never cached -- so with the signs module on, *every* right-click on *any* sign (an ordinary
        // sign, a music sign without an info sign, a sign that is not ours) paid a full pass. 500
        // placed music signs made that 500 Location.equals per click.
        //
        // An info sign is found by SignUtils.findSign, which offsets the search vertically and nothing
        // else, so the player it belongs to is in the same chunk column; the 3x3 neighbourhood covers
        // that with room to spare and keeps the scan bounded whatever the player count. Chosen over
        // caching the negative result, which is what the review suggested: a negative cache needs
        // invalidating on every block player creation, destruction and info-sign reassignment, and
        // missing one of those makes an info sign silently stop working -- a functional regression in
        // exchange for a few hundred pointer comparisons.
        World world = location.getWorld();
        if (world == null) {
            return Optional.empty();
        }
        int chunkX = location.getBlockX() >> 4;
        int chunkZ = location.getBlockZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (AbstractBlockPlayer player : findByChunk(world, chunkX + dx, chunkZ + dz)) {
                    if (player.isDestroyed()) continue;
                    if (player.getInfoSign() != null && player.getInfoSign().equals(location)) {
                        infoSignIndex.put(key, player);
                        return Optional.of((T) player);
                    }
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public Location getLocation() {
        // Cloned: this is the api's PositionPlayer.getLocation, so downstream plugins hold the
        // result, and a caller that mutates it would move this player's own idea of where it is.
        Location location = this.getTargetLocation();
        return location == null ? null : location.clone();
    }

    @Override
    public int getRange() {
        return this.getDistance();
    }

    @Override
    public void setRange(int range) {
        this.setDistance(range);
    }

    public Location getTargetLocation() {
        return this.targetLocation;
    }

    public void setTargetLocation(Location targetLocation) {
        this.targetLocation = targetLocation;
    }

    // Song end is routed to the model, which owns looping and playlists.
    @Override
    protected void onSongFinished() {
        this.onSongEnd();
    }

    // Song end can build or destroy block players, so it belongs on this block's region.
    @Override
    protected Location dispatchLocation() {
        return this.targetLocation;
    }

    public void playTick(@NotNull Player player, int tick) {
        if (this.destroyed) {
            return;
        }
        Location targetLocation = this.getTargetLocation();
        World targetWorld = targetLocation != null ? targetLocation.getWorld() : null;
        if (targetWorld == null) {
            return;
        }
        if (player.getWorld() != targetWorld) {
            return;
        }

        // Range membership, and the MusicBoxRangeStateChangeEvent that reports it, belong to the
        // range scan: RangePlayerModel adds and removes listeners there and fires the event on the
        // actual transition. playTick only runs for listeners the scan currently holds, so
        // re-deriving the transition here could never see one -- see
        // RangePlayerModel.fireRangeStateChange.
        if (!this.rangePlayerModel.isPlayerInRange(player)) {
                return;
        }
        CompiledSong compiled = this.compiledSong;
        if (compiled == null || compiled.noteStart(tick) >= compiled.noteEnd(tick)) {
                return;
        }

        int playbackVolume = Math.max(0, Math.min(100, this.musicBoxModel.getVolume()));
        int listenerVolume = Math.max(0, Math.min(100, VolumeManager.getPlayerVolume(player)));
        if (this.volume <= 0 || playbackVolume == 0 || listenerVolume == 0 || this.getDistance() <= 0) {
                return;
        }
        // Everything fixed for this tick is computed once; only layer volume and note velocity
        // vary per note, and the emitter applies those.
        float baseVolume = NoteEmitter.baseVolume(this.volume, playbackVolume, listenerVolume,
            this.getDistance());
        // A block player never leaves mono: channelMode defaults to MonoMode and only the radio
        // player ever replaces it.
        // A block player is always mono: its sound already comes from a fixed point in the
        // world, so panning it relative to the listener would fight that.
        float stereoWidth = 0F;
        NoteEmitter.emitTick(player, targetLocation, compiled, tick, baseVolume,
            this.soundCategory, this.enable10Octave, stereoWidth);
    }

    public void setStoredPlaybackSpeedMultiplier(float playbackSpeedMultiplier) {
        this.musicBoxModel.setPlaybackSpeedMultiplier(playbackSpeedMultiplier);
        // Push it into the cursor so the speed change takes effect immediately.
        this.setPlaybackSpeed(this.musicBoxModel.getPlaybackSpeedMultiplier());
    }

    @Override
    public boolean isDestroyed() {
        return this.destroyed;
    }

    @Override
    public void destroy() {
        // Inference for callers that gave no reason; every other call site should pass one.
        DestroyReason inferred = DestroyReason.UNKNOWN;
        try {
            if (this.musicBoxModel.isSongEndNormal()) {
                // onSongEnd() branch where the song finished with nothing queued after it
                inferred = DestroyReason.SONG_END;
            } else if (this.musicBoxModel.isNextCreated()) {
                // A new player already took over this location (song change / speed change):
                // a handover, not a termination.
                inferred = DestroyReason.REPLACED;
            }
        } catch (Exception ignored) {
            // A failed inference must not block the destroy itself
        }
        this.destroy(inferred);
    }

    // Destroy with an explicit reason. Every termination path funnels through here, and this is
    // where MusicBoxPlayerDestroyEvent is dispatched. Subclasses needing extra cleanup must
    // override this method, not the no-arg destroy(): call sites that invoke destroy(reason)
    // directly would bypass the latter.
    public void destroy(DestroyReason reason) {
        if (this.destroyed) {
            return;
        }
        this.destroyed = true;

        // Event delivery belongs to the block's region. Shutdown/reload can call destroy() from
        // the global region, so queue it there instead of calling PluginManager on the wrong
        // thread. The player is already marked destroyed, matching the public event contract.
        try {
            Location snapshot = null;
            try {
                snapshot = this.getLocation();
            } catch (Exception ignored) {
                // Reading the location can fail once the world is unloaded; the event still goes out
            }
            MusicBoxSong currentSong = null;
            try {
                currentSong = this.musicBoxModel.getMusicBoxSong();
            } catch (Exception ignored) {
                // Same as above
            }
            MusicBoxPlayerDestroyEvent event = new MusicBoxPlayerDestroyEvent(
                this, snapshot, currentSong, reason == null ? DestroyReason.UNKNOWN : reason);
            Runnable dispatch = () -> {
                try {
                    Bukkit.getPluginManager().callEvent(event);
                } catch (Exception ex) {
                    logger.debug("Exception dispatching MusicBoxPlayerDestroyEvent: {}", ex.getMessage());
                }
            };
            if (snapshot != null && snapshot.getWorld() != null && !com.huidu.musicboxplus.common.utils.scheduler.Scheduler.ownsRegion(snapshot)) {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.region(snapshot, dispatch);
            } else {
                dispatch.run();
            }
        } catch (Exception ex) {
            logger.debug("Exception dispatching MusicBoxPlayerDestroyEvent: {}", ex.getMessage());
        }

        if (this.tickTask != null) {
            this.tickTask.cancel();
            this.tickTask = null;
        }

        try {
            super.destroy();
        } catch (Exception ex) {
            logger.debug("Exception during super.destroy(): {}", ex.getMessage());
        }

        try {
            unindexChunk(this);
            if (!this.musicBoxModel.isNextCreated()) {
                // remove(key, value): destroy can run from the block's region, from the global cleanup
                // and from shutdown. Between the isNextCreated() check above and this call another
                // thread may already have registered a NEW player for the same location, and a plain
                // remove(key) would delete that one -- leaving it audible but unindexed, so nothing
                // could ever find and stop it.
                players.remove(this.locationKey, this);
            }
        } catch (Exception ex) {
            logger.debug("Exception removing player from map: {}", ex.getMessage());
        }

        boolean normalEnd = false;
        try {
            normalEnd = this.musicBoxModel.isSongEndNormal();
        } catch (Exception ex) {
            logger.debug("Exception checking song end status: {}", ex.getMessage());
        }

        if (normalEnd) {
            try {
                this.songEnd();
            } catch (Exception ex) {
                logger.debug("Exception during songEnd(): {}", ex.getMessage());
            }
        }

        Location infoSign = this.getInfoSign();
        if (infoSign != null) {
            // LocationKey tolerates a null world, so dropping the index entry is always safe.
            infoSignIndex.remove(new LocationKey(infoSign));
            // destroy() is reachable off the block's region (performCleanup / cleanupWorld)
            // for players whose world is already gone. Scheduler.regionNow dereferences the
            // location's world (Bukkit.isOwnedByCurrentRegion / getRegionScheduler), which
            // throws on Folia when the world is null. Only schedule the block-touching clear
            // when the info sign's world is still present.
            if (infoSign.getWorld() != null) {
                final Location finalInfoSign = infoSign;
                final boolean nextCreated = this.musicBoxModel.isNextCreated();
                // Clearing the info sign touches block state -> must run on the region owning it.
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.regionNow(finalInfoSign, () -> {
                    try {
                        if (!nextCreated) {
                            SignUtils.clearInfoSign(finalInfoSign);
                        }
                    } catch (Exception ex) {
                        logger.debug("Exception clearing info sign: {}", ex.getMessage());
                    }
                });
            }
        }

        try {
            this.rangePlayerModel.destroy();
        } catch (Exception ex) {
            logger.debug("Exception destroying range player model: {}", ex.getMessage());
        }

        try {
            this.musicBoxModel.destroy();
        } catch (Exception ex) {
            logger.debug("Exception destroying music box model: {}", ex.getMessage());
        }

        try {
            PlayerManager.unregisterPlayer(this);
        } catch (Exception ex) {
            logger.debug("Exception unregistering player: {}", ex.getMessage());
        }
    }

    protected abstract void songEnd();

    @Override
    public MusicBoxSongPlayerModel getMusicBoxModel() {
        return this.musicBoxModel;
    }


    public RangePlayerModel getRangePlayerModel() {
        return this.rangePlayerModel;
    }

    public int getCurrentTick() {
        return this.getTick();
    }


    public LocationKey getLocationKey() {
        return this.locationKey;
    }

    public void adjustStoredVolume(int delta) {
        this.musicBoxModel.adjustVolume(delta);
        this.saveStoredVolumeAsync();
    }

    public void setStoredVolume(int volume) {
        this.musicBoxModel.setVolume(volume);
        this.saveStoredVolumeAsync();
    }

    public void deleteStoredVolume() {
        Location location = this.getLocation();
        if (location == null) {
            return;
        }
        com.huidu.musicboxplus.common.utils.AsyncTaskManager.runAsync(() -> {
            try {
                DatabaseLoader.getBase().deleteBlockPlayerVolume(location);
            } catch (Exception ex) {
                logger.debug("Exception deleting stored block-player volume: {}", ex.getMessage());
            }
        });
    }

    private void loadStoredVolume() {
        Location location = this.getLocation();
        if (location == null) {
            return;
        }
        com.huidu.musicboxplus.common.utils.AsyncTaskManager.runAsync(() -> {
            Integer storedVolume = DatabaseLoader.getBase().getBlockPlayerVolume(location);
            if (storedVolume != null) {
                com.huidu.musicboxplus.common.utils.scheduler.Scheduler.regionNow(location, () -> {
                    if (!this.destroyed) {
                        this.musicBoxModel.setVolume(storedVolume);
                    }
                });
            }
        });
    }

    private void saveStoredVolumeAsync() {
        Location location = this.getLocation();
        if (location == null) {
            return;
        }
        int volume = this.musicBoxModel.getVolume();
        com.huidu.musicboxplus.common.utils.AsyncTaskManager.runAsync(() -> {
            try {
                DatabaseLoader.getBase().saveBlockPlayerVolume(location, volume);
            } catch (Exception ex) {
                logger.debug("Exception saving stored block-player volume: {}", ex.getMessage());
            }
        });
    }
}
