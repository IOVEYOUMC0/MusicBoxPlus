package com.huidu.musicboxplus.core.player;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.player.MusicBoxSongPlayer;
import com.huidu.musicboxplus.common.utils.scheduler.Scheduler;
import com.huidu.musicboxplus.core.engine.CompiledSong;
import com.huidu.musicboxplus.core.engine.PlaybackClock;
import com.huidu.musicboxplus.core.engine.PlaybackCursor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Base for everything that plays a song: holds the listeners, the volume settings and the
// cursor, and turns "a tick came due" into per-listener work on the right thread.
//
// One clock drives every player on the server. A player that is not playing reports no next
// tick, so it costs nothing while idle.
//
// Sound is produced by playTick, which always runs on the thread that owns the listener. The
// tick is passed as an argument rather than staged in shared fields, so a listener can never
// observe a tick belonging to another listener's slice, and the tick a player reports is the
// one it is actually on.
public abstract class AbstractEnginePlayer implements MusicBoxSongPlayer {

    // Shared by every player. Started on first use and never stopped: it parks when nothing is
    // registered.
    private static final PlaybackClock CLOCK = new PlaybackClock(System::nanoTime, "MusicBox-Playback");

    // Lazily started, but never restarted: destroy() runs during onDisable, after the clock has
    // been stopped, and starting a thread there leaves it running past plugin shutdown.
    private static volatile boolean clockShutDown = false;

    private static PlaybackClock clock() {
        if (!CLOCK.isRunning() && !clockShutDown) {
            CLOCK.start();
        }
        return CLOCK;
    }

    public static void shutdownClock() {
        clockShutDown = true;
        CLOCK.shutdown();
    }

    // Re-arms clock() after a disable->enable on the same classloader. Without this the flag stays
    // set from the previous onDisable and the plugin starts up silent: every player registers with
    // a clock that will never be started again.
    public static void resetClock() {
        clockShutDown = false;
    }

    public static int activePlayerCount() {
        return CLOCK.targetCount();
    }

    // Listeners, mapped to whether they were last seen in range. Written from each listener's
    // own thread during playTick.
    protected final Map<UUID, Boolean> playerList = new ConcurrentHashMap<>();

    // The live Player object behind each listener, as a cache for dispatch. Every tick resolves a
    // Player per listener, and the range scan that admits them already holds the reference, so
    // looking it up in Bukkit's global player table again is wasted work (40 songs x 10 listeners x
    // 20/s = 8000 lookups/s). It stays a cache rather than becoming the membership set on purpose:
    // listeners are also admitted by UUID alone while offline (RangePlayerModel.onPlayerEnterRange),
    // and those must keep playing the moment they come back, so UUIDs stay authoritative and a miss
    // still falls back to Bukkit.getPlayer. Refreshed with put, not putIfAbsent: a player who quits
    // and rejoins inside one scan interval must not be answered from the dead object.
    final Map<UUID, Player> resolvedListeners = new ConcurrentHashMap<>();

    protected volatile byte volume = 100;
    protected volatile boolean enable10Octave;
    protected volatile SoundCategory soundCategory = SoundCategory.RECORDS;

    private final PlaybackCursor cursor;
    private volatile int distance = 16;
    private volatile boolean destroyed;
    private long songEndReported = Long.MIN_VALUE;

    private final PlaybackClock.Target target = new PlaybackClock.Target() {
        @Override
        public PlaybackCursor cursor() {
            return cursor;
        }

        @Override
        public void playTicks(long playbackVersion, int firstTick, int count) {
            dispatchTicks(playbackVersion, firstTick, count);
        }

        @Override
        public void songFinished(long playbackVersion) {
            reportSongEnd(playbackVersion);
        }

        @Override
        public boolean alive() {
            return !destroyed;
        }
    };

    protected AbstractEnginePlayer(CompiledSong song) {
        this.cursor = new PlaybackCursor(song);
        clock().register(target);
    }

    // Where playback events belong. Song end can build or destroy block players, so it has to
    // run on the region owning that block; a player without a location uses the global region.
    protected abstract Location dispatchLocation();

    // Produce this tick's sound for one listener. Runs on the listener's own thread.
    protected abstract void playTick(Player listener, int tick);

    // Called once when the song runs out, on the region from dispatchLocation.
    protected abstract void onSongFinished();

    private void dispatchTicks(long playbackVersion, int firstTick, int count) {
        if (!isCurrentPlayback(playbackVersion) || playerList.isEmpty()) {
            return;
        }
        // The clock runs on its own thread, so a tick can come due in the middle of onDisable.
        // Scheduling on a disabled plugin throws, and Bukkit logs the whole stack trace.
        MusicBox musicBox = MusicBox.getInstance();
        if (musicBox == null || musicBox.isShuttingDown() || !musicBox.isEnabled()) {
            return;
        }
        // On plain Paper/Spigot every entity dispatch lands on the same main thread, so scheduling
        // per player is waste (one queue hop and closure per player per tick). Collect the players
        // once and run them in one batch; on Folia this still schedules per entity to each region thread.
        if (!Scheduler.isFolia()) {
            if (!Bukkit.isPrimaryThread()) {
                // Clock thread -> main thread, one dispatch for every listener. Routed through the
                // Scheduler facade like every other scheduling call (the facade is the one place
                // allowed to name Paper's scheduler API, which keeps the Folia audit a single scan).
                Scheduler.global(() -> dispatchTicksInline(playbackVersion, firstTick, count));
            } else {
                dispatchTicksInline(playbackVersion, firstTick, count);
            }
            return;
        }
        // Folia: one dispatch per listener, because each listener's region thread is the only place
        // that may emit for them. Reviewed for the allocations it costs per listener per tick (the
        // lambda below, the scheduler's task wrapper) and left as it is: batching listeners is what
        // the non-Folia branch above does precisely because they all run on one thread, and Folia
        // gives no such thread. Reusing one Runnable per listener would mean staging firstTick/count
        // in shared fields, which two dispatches for the same listener can overlap in.
        for (UUID uuid : playerList.keySet()) {
            Player listener = resolveListener(uuid);
            if (listener == null) {
                continue;
            }
            Scheduler.entity(listener, () -> {
                if (!isCurrentPlayback(playbackVersion) || !listener.isOnline()) {
                    return;
                }
                for (int i = 0; i < count && isCurrentPlayback(playbackVersion); i++) {
                    playTick(listener, firstTick + i);
                }
            });
        }
    }

    private void dispatchTicksInline(long playbackVersion, int firstTick, int count) {
        for (UUID uuid : playerList.keySet()) {
            Player listener = resolveListener(uuid);
            if (listener == null || !listener.isOnline()) {
                continue;
            }
            if (!isCurrentPlayback(playbackVersion)) {
                return;
            }
            for (int i = 0; i < count && isCurrentPlayback(playbackVersion); i++) {
                playTick(listener, firstTick + i);
            }
        }
    }

    private boolean isCurrentPlayback(long playbackVersion) {
        return !destroyed && cursor.playbackVersion() == playbackVersion;
    }

    private void reportSongEnd(long playbackVersion) {
        if (!isCurrentPlayback(playbackVersion) || songEndReported == playbackVersion) {
            return;
        }
        songEndReported = playbackVersion;
        dispatchSongEnd(() -> {
            if (isCurrentPlayback(playbackVersion)) {
                onSongFinished();
            }
        });
    }

    protected void dispatchSongEnd(Runnable finish) {
        Location at = dispatchLocation();
        if (at != null) {
            Scheduler.region(at, finish);
        } else {
            Scheduler.global(finish);
        }
    }

    public CompiledSong getSong() {
        return cursor.song();
    }

    // Replacing the song restarts it and re-arms the end report, which is what repeat-one and a
    // track change both need.
    public void setSong(CompiledSong song) {
        cursor.setSong(song);
        if (cursor.isPlaying()) {
            clock().register(target);
        }
    }

    @Override
    public int getTick() {
        return cursor.tick();
    }

    @Override
    public void setTick(int tick) {
        cursor.seek(tick);
        if (cursor.isPlaying()) {
            clock().register(target);
        }
    }

    @Override
    public boolean isPlaying() {
        return cursor.isPlaying();
    }

    @Override
    public void setPlaying(boolean playing) {
        cursor.setPlaying(playing);
        if (playing) {
            clock().register(target);
        }
    }

    public float getPlaybackSpeed() {
        return cursor.speed();
    }

    public void setPlaybackSpeed(float speed) {
        cursor.setSpeed(speed);
    }

    public int getDistance() {
        return distance;
    }

    public void setDistance(int distance) {
        this.distance = Math.max(0, distance);
    }

    public void setEnable10Octave(boolean enable10Octave) {
        this.enable10Octave = enable10Octave;
    }

    public boolean isEnable10Octave() {
        return enable10Octave;
    }

    public void addPlayer(Player player) {
        if (player != null) {
            playerList.putIfAbsent(player.getUniqueId(), true);
            resolvedListeners.put(player.getUniqueId(), player);
        }
    }

    public void addPlayer(UUID uuid) {
        if (uuid != null) {
            playerList.putIfAbsent(uuid, true);
        }
    }

    /**
     * The live Player for a listener: the reference recorded when they were added, or the global
     * player table for a listener admitted by UUID only (offline at the time).
     *
     * A recorded object can only go stale by the player leaving, and isOnline() is
     * checked by every caller before anything is played, so the worst case is one skipped dispatch
     * until the next range scan drops them.
     */
    Player resolveListener(UUID uuid) {
        Player known = resolvedListeners.get(uuid);
        return known != null ? known : Bukkit.getPlayer(uuid);
    }

    public void removePlayer(Player player) {
        if (player != null) {
            removePlayer(player.getUniqueId());
        }
    }

    // The listener's own volume setting, clamped. Shared by the players that follow a person
    // around; a block player scales by distance instead.
    protected int resolvePlaybackVolume(Player listener) {
        if (listener == null) {
            return 100;
        }
        return Math.max(0, Math.min(100, VolumeManager.getPlayerVolume(listener)));
    }

    public void removePlayer(UUID uuid) {
        if (uuid != null) {
            playerList.remove(uuid);
            resolvedListeners.remove(uuid);
        }
    }

    @Override
    public Set<UUID> getPlayers() {
        return playerList.keySet();
    }

    // Whether the player tears itself down as soon as the last listener leaves. Always off:
    // MusicBox runs its own idle timeout instead, which survives a listener stepping out of
    // range for a moment.
    public boolean getAutoDestroy() {
        return false;
    }

    @Override
    public boolean isDestroyed() {
        return destroyed;
    }

    @Override
    public void destroy() {
        if (destroyed) {
            return;
        }
        destroyed = true;
        cursor.setPlaying(false);
        clock().unregister(target);
        playerList.clear();
        resolvedListeners.clear();
    }
}
