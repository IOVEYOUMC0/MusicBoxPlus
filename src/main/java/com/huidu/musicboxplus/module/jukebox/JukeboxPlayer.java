package com.huidu.musicboxplus.module.jukebox;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.api.event.MusicBoxPlayerDestroyEvent.DestroyReason;
import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.common.Permissions;
import com.huidu.musicboxplus.common.utils.NoteParticleColor;
import com.huidu.musicboxplus.common.utils.SignUtils;
import com.huidu.musicboxplus.core.player.AbstractBlockPlayer;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
import com.huidu.musicboxplus.module.jukebox.minecraft.JukeboxFactory;
import com.huidu.musicboxplus.module.sign.SignPlaylistUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Jukebox;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.function.Consumer;

public class JukeboxPlayer extends AbstractBlockPlayer implements com.huidu.musicboxplus.api.player.VanillaJukeboxPlayback {
    private Location infoSign;
    private static final long BLOCK_CHECK_INTERVAL_MS = 5000L;
    // The decorative note particle: one per second of real time, whatever the server tick rate is.
    static final long PARTICLE_INTERVAL_MILLIS = 1000L;
    // Wall-clock pace for the note particle; see tick().
    private long nextParticleAt = 0L;
    // Wall-clock throttle for the "is the jukebox block still here / still holding a disc" check.
    // A song-tick gate cannot be used: the tick mirror freezes at 0 whenever the jukebox has no
    // listeners in range (playTick, the only thing that advances it, never runs), so tick % 100 == 0
    // would hold every timer tick and read BlockState ~20x/s. Wall-clock is listener-independent.
    private long nextBlockCheckAt = 0L;

    private JukeboxPlayer(IPlayList list, int range, Jukebox box) {
        this(list, range, box, 1.0f);
    }

    private JukeboxPlayer(IPlayList list, int range, Jukebox box, float speedMultiplier) {
        super(list, box.getLocation(), range, speedMultiplier);
        // Playback is starting here, so any "this disc already finished" mark for the block is
        // stale. Also the only place that sees a playback start for every entry point (click,
        // hopper, redstone, playlist rotation, reload restore).
        JukeboxPlaybackState.markPlaying(box.getLocation());
        SignUtils.findSign(box.getLocation()).ifPresent(sign -> {
            this.infoSign = sign.getLocation();
            SignPlaylistUtils.setPlayListInfo(this.infoSign, list);
        });
        this.sendNowPlayingActionBar(box);
    }

    private void sendNowPlayingActionBar(Jukebox box) {
        MusicBoxSong currentSong = (MusicBoxSong) this.getMusicBoxModel().getPlayList().getCurrent();
        if (currentSong == null) return;
        String author = currentSong.getAuthor();
        Component msg;
        if (author != null && !author.isEmpty()) {
            msg = Component.text("♪ ", NamedTextColor.GOLD)
                .append(Component.text(currentSong.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" - ", NamedTextColor.GRAY))
                .append(Component.text(author, NamedTextColor.WHITE));
        } else {
            msg = Component.text("♪ ", NamedTextColor.GOLD)
                .append(Component.text(currentSong.getName(), NamedTextColor.YELLOW));
        }
        // Not getNearbyPlayers: it walks the chunks in the radius, and on Folia a 64-block box
        // reaches chunks owned by a neighbouring region, which throws. getPlayers() is a plain
        // per-world list with no chunk access, and cheaper at realistic player counts anyway.
        Location center = box.getLocation().clone();
        // The player's own range, not a hardcoded 64: those agree only at the default
        // jukeboxRadius. Lowering it used to announce the song to people standing too far away to
        // hear it, and raising it left everyone past 64 blocks hearing an unannounced song.
        double range = this.getRange();
        double radiusSquared = range * range;
        for (Player player : center.getWorld().getPlayers()) {
            com.huidu.musicboxplus.common.utils.scheduler.Scheduler.entity(player, () -> {
                if (!player.isOnline() || player.getWorld() != center.getWorld()) return;
                double dx = player.getX() - center.getX();
                double dy = player.getY() - center.getY();
                double dz = player.getZ() - center.getZ();
                if (dx * dx + dy * dy + dz * dz <= radiusSquared) player.sendActionBar(msg);
            });
        }
    }

    public static void onJukeboxClick(Jukebox jukebox, ItemStack clickedItem, PlayerInteractEvent event) {
        JukeboxPlayer existingPlayer = AbstractBlockPlayer.findByLocation(jukebox.getLocation());
        if (clickedItem == null && existingPlayer == null) {
            return;
        }
        if (existingPlayer != null) {
            existingPlayer.destroy(DestroyReason.MANUAL_STOP);
        }
        if (clickedItem == null) {
            return;
        }
        MusicBoxSong song = MusicBoxSongManager.findByItem(clickedItem).orElse(null);
        if (song == null) {
            return;
        }
        if (song.shouldUseVanillaJukeboxPlayback()) {
            return;
        }
        event.setCancelled(true);
        ItemStack recordItem = clickedItem.clone();
        recordItem.setAmount(1);
        int remaining = clickedItem.getAmount() - 1;
        event.getPlayer().getInventory().setItemInMainHand(remaining > 0 ? withAmount(clickedItem, remaining) : null);
        JukeboxFactory.getJukebox(jukebox).setJukebox(recordItem);
        JukeboxPlayer.createNew(jukebox);
    }

    private static ItemStack withAmount(ItemStack source, int amount) {
        ItemStack item = source.clone();
        item.setAmount(amount);
        return item;
    }

    public static void createNew(Jukebox snapshot) {
        createNew(snapshot, null);
    }

    public static void createNew(Jukebox snapshot, Consumer<JukeboxPlayer> onRestore) {
        try {
            // Read the live block state, not the caller's snapshot. Callers capture the state
            // before the disc is swapped (BlockInteractionListener snapshots it, then
            // eject()/insert() mutate the live block), so the snapshot still holds the OLD disc:
            // inserting a MusicBox disc over a vanilla one read back as "some non-MusicBox record"
            // and bailed out below without ever starting playback.
            Jukebox jukebox = snapshot.getLocation().getBlock().getState(false) instanceof Jukebox live
                    ? live
                    : snapshot;
            ItemStack record = jukebox.getRecord();
            MusicBoxSong currentSong = MusicBoxSongManager.findByItem(record).orElse(null);
            if (currentSong != null && currentSong.shouldUseVanillaJukeboxPlayback()) {
                return;
            }
            // A record that is not a MusicBox disc must not reach the playlist constructor: it
            // ejects the disc and pulls one out of an adjacent chest.
            if (currentSong == null && record != null && record.getType() != Material.AIR) {
                return;
            }
            JukeboxPlaylistImpl playlist = new JukeboxPlaylistImpl(jukebox.getLocation());
            JukeboxStartGuard expected = JukeboxStartGuard.capture(playlist, list -> {
                MusicBoxSong selected = list.getCurrent();
                return selected == null ? null : selected.getHash();
            });
            if (expected == null) {
                MusicBox.getInstance().getLogger().fine("Skipping jukebox player creation without a current song at " + jukebox.getLocation());
                return;
            }
            // Deferred until the arrangement is in memory, so inserting a disc never makes the
            // region thread read and parse the .nbs. Warm songs still construct inline.
            //
            // The disc is pinned here and re-checked on arrival: compilation is asynchronous, and in
            // that window the player can swap in a different disc (or take this one out). Building
            // the playlist anyway started the OLD song list against the NEW disc, and the swap's own
            // createNew then found a player already occupying the location and did nothing.
            // Capture AFTER construction: an empty jukebox may now hold a disc from its chest.
            com.huidu.musicboxplus.core.player.PlaybackSetup.whenReady(playlist,
                    run -> com.huidu.musicboxplus.common.utils.scheduler.Scheduler.region(jukebox.getLocation(), run),
                    () -> {
                        // Re-checked on arrival: the disc may have been taken out, or another
                        // player may already have been built here, while the song compiled.
                        if (com.huidu.musicboxplus.core.player.AbstractBlockPlayer.findByLocation(jukebox.getLocation()) != null) {
                            return;
                        }
                        if (!stillMatches(jukebox, expected)) {
                            return;
                        }
                        JukeboxPlayer player = new JukeboxPlayer(playlist,
                                MusicBox.getInstance().getConfigObject().getJukeboxRadius(), jukebox);
                        if (onRestore != null) {
                            onRestore.accept(player);
                        }
                        com.huidu.musicboxplus.core.player.PlaybackSetup.prefetchNext(playlist);
                    });
        } catch (JukeboxPlaylistInitException e) {
            MusicBox.getInstance().getLogger().fine("Cannot create jukebox player: " + e.getMessage());
        }
    }

    /** Whether the jukebox still holds the song selected by the constructed playlist. */
    private static boolean stillMatches(Jukebox jukebox, JukeboxStartGuard expected) {
        if (!(jukebox.getLocation().getBlock().getState(false) instanceof Jukebox live)) {
            return false;
        }
        ItemStack liveRecord = live.getRecord();
        if (liveRecord == null || liveRecord.getType() == Material.AIR) {
            return false;
        }
        MusicBoxSong liveSong = MusicBoxSongManager.findByItem(liveRecord).orElse(null);
        return expected.stillMatches(liveSong == null ? null : liveSong.getHash());
    }

    // True when the click was consumed by opening the control panel. A jukebox with nothing
    // playing consumes nothing: sneaking is how a player places a block against it, so
    // swallowing the click there makes it impossible to build next to one.
    public static boolean onSneakingClick(Jukebox jukebox, Player player) {
        JukeboxPlayer songPlayer = AbstractBlockPlayer.findByLocation(jukebox.getLocation());
        if (songPlayer == null) {
            return false;
        }
        if (MusicBox.getInstance().getConfigObject().isBlockPlayerControlPermission() && !player.hasPermission(Permissions.CONTROL)) {
            com.huidu.musicboxplus.common.utils.MessageUtils.send(player, com.huidu.musicboxplus.common.lang.Lang.NO_PERMISSIONS);
            return true;
        }
        songPlayer.getControl().open(player);
        return true;
    }

    public static void onRedstone(Jukebox box, Block source, int power) {
        if (power > 0) {
            JukeboxPlayer player = AbstractBlockPlayer.findByLocation(box.getLocation());
            if (player == null) {
                // Only create a player when none exists: treating a redstone pulse as a skip
                // (startNext) on an already-playing jukebox would eject an extra disc.
                JukeboxPlayer.createNew(box);
            }
        }
    }

    // Restores playback for jukeboxes that still hold a MusicBox disc after a server restart.
    // Runs on the chunk's region thread (ChunkLoadEvent), so block state reads are safe. Only
    // chunks that load after the plugin finished startup reach this; the startup pass in
    // MusicBox#restoreJukeboxesInLoadedChunks covers chunks that were already loaded then.
    public static void restoreJukeboxesInChunk(Chunk chunk) {
        if (!MusicBox.getInstance().isJukeboxModuleEnabled()) {
            return;
        }
        // Filtered by the server, before it builds anything.
        //
        // Chunk#getTileEntities() allocates a BlockState for every tile entity in the chunk -- chests,
        // hoppers, furnaces, signs, banners -- and with snapshot mode on it copies each block entity's
        // NBT, which for a container means its inventory. This runs on every chunk load for the whole
        // life of the server, to find the usually-zero jukeboxes. Paper's Predicate overload applies
        // the test to the Block first, so a chunk with fifty chests now costs fifty Material compares
        // instead of fifty BlockState snapshots. Snapshot mode is deliberately left on: the state is
        // handed to createNew, and a live handle would change what its later reads return.
        for (BlockState state : chunk.getTileEntities(
                block -> block.getType() == Material.JUKEBOX, true)) {
            if (!(state instanceof Jukebox jukebox)) {
                continue;
            }
            // Skip boxes a player is already attached to: the click/redstone/hopper paths may
            // have recreated a player before the chunk event got here, and a duplicate would
            // start the playlist over instead of resuming it.
            if (AbstractBlockPlayer.findByLocation(jukebox.getLocation()) != null) {
                continue;
            }
            ItemStack record = jukebox.getRecord();
            if (record == null || record.getType() == Material.AIR) {
                continue;
            }
            // Only MusicBox discs qualify. createNew does not guard on this itself (a vanilla
            // record reaches the playlist constructor, which ejects it and may pull a disc from
            // an adjacent chest), so restore must apply the same check the manual click path
            // does -- otherwise every vanilla jukebox in a loaded chunk gets hijacked on restart.
            MusicBoxSong song = MusicBoxSongManager.findByItem(record).orElse(null);
            if (song == null || song.shouldUseVanillaJukeboxPlayback()) {
                continue;
            }
            // A disc that had already finished (or was paused/stopped) must stay silent: "the block
            // holds a disc" is not "should be playing". This is what stopped a reload from starting
            // every played-to-the-end jukebox over from the beginning; see JukeboxPlaybackState.
            if (!JukeboxPlaybackState.shouldResume(jukebox.getLocation(), song.getHash())) {
                continue;
            }
            JukeboxPlayer.createNew(jukebox);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isDestroyed()) {
            return;
        }
        long now = System.currentTimeMillis();
        Location loc = this.getTargetLocation();
        // Only while actually playing. A paused or stopped jukebox showing note particles reads
        // as still running, and vanilla shows none in that state either.
        //
        // Gated by the wall clock, not by the tick the timer happens to run on: this is the visual
        // for a song that advances in real time, so pacing it in ticks made /tick rate raise the
        // particle rate with it (at 100 tps the "one per second" below became five). One second is
        // visually enough, as before.
        if (loc != null && this.isPlaying() && now >= this.nextParticleAt) {
            World world = loc.getWorld();
            if (world != null) {
                this.nextParticleAt = now + PARTICLE_INTERVAL_MILLIS;
                // Playback is plugin-driven, so the block never enters vanilla's "playing" state
                // and emits no note particles of its own; spawn them here instead.
                double x = loc.getBlockX() + 0.5;
                double y = loc.getBlockY() + 1.2;
                double z = loc.getBlockZ() + 0.5;
                // With a count of 0 the offset argument carries the colour instead of a spread. It
                // is a fraction of a hue turn, not a note number: see NoteParticleColor.
                world.spawnParticle(Particle.NOTE, x, y, z, 0,
                    NoteParticleColor.random(), 0, 0);
            }
        }
        if (now < this.nextBlockCheckAt) {
            return;
        }
        this.nextBlockCheckAt = now + BLOCK_CHECK_INTERVAL_MS;
        // tick() runs on this block's region (see AbstractBlockPlayer), so the block/state
        // access below is already on the owning thread and runs inline.
        if (loc == null) {
            return;
        }
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
            return;
        }
        // Take a single BlockState snapshot: every getState() copies the tile entity.
        BlockState state = loc.getBlock().getState();
        if (!(state instanceof Jukebox)) {
            this.deleteStoredVolume();
            this.destroy();
            return;
        }
        ItemStack record = ((Jukebox) state).getRecord();
        if (record == null || record.getType() == Material.AIR) {
            this.destroy();
        }
    }

    @Override
    protected JukeboxPlayer runNextSong(IPlayList list) {
        @NotNull BlockState state = Objects.requireNonNull(this.getTargetLocation()).getBlock().getState();
        if (state instanceof Jukebox) {
            MusicBoxSong currentSong = (MusicBoxSong) list.getCurrent();
            if (currentSong != null && currentSong.shouldUseVanillaJukeboxPlayback()) {
                this.getMusicBoxModel().setNextCreated(true);
                return null;
            }
            JukeboxPlayer nextPlayer = new JukeboxPlayer(list, this.getRange(), (Jukebox) state, this.getMusicBoxModel().getPlaybackSpeedMultiplier());
            this.getMusicBoxModel().copySettingsTo(nextPlayer.getMusicBoxModel());
            return nextPlayer;
        }
        this.getMusicBoxModel().setNextCreated(false);
        return null;
    }

    // A song reaching its natural end deliberately does nothing: the disc stays in the jukebox,
    // matching vanilla, where a finished disc is not ejected either and has to be taken back out
    // by hand.
    //
    // Do not call setRecord(null) here. That erases rather than ejects: the disc is neither
    // dropped nor returned, it simply vanishes from the world.
    //
    // Do not switch to eject() either. A dropped disc despawns after five minutes, so it is lost
    // whenever no player is around, and eject() acts on the world directly, which means a later
    // update() writes the stale disc from this snapshot back in.
    @Override
    protected void songEnd() {
    }

    @Override
    public Location getInfoSign() {
        return this.infoSign;
    }

    // ==================== "Is this jukebox supposed to be playing" ====================
    //
    // Only "the block holds a MusicBox disc" survives a restart, and the restore paths (startup scan
    // and ChunkLoadEvent) read that as "should be playing". Without a remembered state, a disc that
    // had already finished -- or that the player had paused or stopped -- started over on the next
    // /reload, PlugMan reload or server restart. Vanilla never does that. See JukeboxPlaybackState.

    private Integer currentSongHash() {
        if (this.getMusicBoxModel() == null) {
            return null;
        }
        IPlayList list = this.getMusicBoxModel().getPlayList();
        MusicBoxSong current = list != null ? (MusicBoxSong) list.getCurrent() : null;
        return current != null ? current.getHash() : null;
    }

    @Override
    public boolean pause() {
        if (!super.pause()) {
            // A listener vetoed the pause, so the jukebox is still playing: nothing to remember.
            return false;
        }
        JukeboxPlaybackState.markNotPlaying(this.getTargetLocation(), currentSongHash());
        return true;
    }

    @Override
    public boolean resume() {
        if (!super.resume()) {
            return false;
        }
        JukeboxPlaybackState.markPlaying(this.getTargetLocation());
        return true;
    }

    // Both reasons mean the jukebox is idle while its disc stays in the block: a stop leaves the
    // player alive only until the caller destroys it, and a song that reaches its end deliberately
    // keeps the disc (see songEnd). Everything else -- handover (REPLACED), reload, shutdown, world
    // unload, a disc taken out -- must NOT be recorded as finished: a handover is a new playback, the
    // reload path restores the state itself, and the remaining cases have no disc left to restore.
    @Override
    public void destroy(DestroyReason reason) {
        if (!this.isDestroyed()
                && (reason == DestroyReason.SONG_END || reason == DestroyReason.MANUAL_STOP)) {
            JukeboxPlaybackState.markNotPlaying(this.getTargetLocation(), currentSongHash());
        }
        super.destroy(reason);
    }
}
