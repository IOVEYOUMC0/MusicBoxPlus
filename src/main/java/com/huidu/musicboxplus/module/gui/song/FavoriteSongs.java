package com.huidu.musicboxplus.module.gui.song;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.common.Permissions;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.AsyncTaskManager;
import com.huidu.musicboxplus.common.utils.ItemUtils;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.scheduler.Scheduler;
import com.huidu.musicboxplus.core.playback.FavoriteStore;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.MusicBoxSongContainer;
import com.huidu.musicboxplus.core.song.MusicBoxSongManager;
import com.huidu.musicboxplus.core.song.songContainers.types.FullSongContainer;
import com.huidu.musicboxplus.core.song.songContainers.types.SubSongContainer;
import com.huidu.musicboxplus.module.gui.GUIActions;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Level;

/** Favorites use the normal library controls, including the playback queue and search. */
public final class FavoriteSongs implements FullSongContainer {
    private static final FavoriteStore STORE = new FavoriteStore(
            MusicBox.getInstance().getDataFolder().toPath().resolve(FavoriteStore.DIRECTORY), work -> {
                var tasks = AsyncTaskManager.getInstance();
                if (tasks == null) throw new RejectedExecutionException("Plugin stopped");
                tasks.getAsyncExecutor().execute(work);
            });

    private List<Integer> keys;

    private FavoriteSongs(List<Integer> keys) {
        this.keys = keys;
    }

    public static void open(PlayerWrapper wrapper) {
        Player player = wrapper.getPlayer();
        if (!ready(player)) return;
        var previous = player.getOpenInventory().getTopInventory();
        STORE.list(player.getUniqueId()).whenComplete((keys, error) -> Scheduler.entity(player, () -> {
            if (!current(player, wrapper, error) || !previous.equals(player.getOpenInventory().getTopInventory())) {
                return;
            }
            var favorites = new FavoriteSongs(keys);
            if (favorites.getSongs().isEmpty()) {
                MessageUtils.send(player, Lang.FAVORITE_EMPTY);
                return;
            }
            new SongContainerGUI(favorites, wrapper).openPage(0, GUIActions.DEFAULT_MODE, "song-list",
                    () -> GUIActions.openDefaultInventory(wrapper));
        }));
    }

    public static void toggle(PlayerWrapper wrapper, MusicBoxSong selected, SongContainerGUI source) {
        Player player = wrapper.getPlayer();
        if (!ready(player)) return;
        // Player-authored adapters have their own identity space and cannot be resolved as catalog keys.
        var song = selected == null || selected.getFile() == null ? null
                : MusicBoxSongManager.findSongByHash(selected.getHash()).orElse(null);
        if (song == null || song.shouldUseVanillaJukeboxPlayback()) {
            MessageUtils.send(player, song == null ? Lang.SONG_NOT_FOUND : Lang.SEARCH_RECORD_USE_DISC);
            return;
        }
        int key = song.getHash();
        STORE.toggle(player.getUniqueId(), key).whenComplete((keys, error) -> Scheduler.entity(player, () -> {
            if (!current(player, wrapper, error)) return;
            MessageUtils.send(player, keys.contains(key) ? Lang.FAVORITE_ADDED : Lang.FAVORITE_REMOVED,
                    "{song}", song.getName());
            if (source != null && source.getContainer() instanceof FavoriteSongs favorites) {
                favorites.keys = keys;
                source.refreshCurrentPage();
            }
        }));
    }

    private static boolean ready(Player player) {
        if (player == null || !player.isOnline() || !MusicBox.getInstance().isPlaybackModuleEnabled()) return false;
        if (!player.hasPermission(Permissions.USE)) {
            MessageUtils.send(player, Lang.NO_PERMISSIONS);
            return false;
        }
        if (!MusicBoxSongManager.isLoaded()) {
            MessageUtils.send(player, Lang.PLUGIN_NOT_LOADED);
            return false;
        }
        return true;
    }

    private static boolean current(Player player, PlayerWrapper wrapper, Throwable error) {
        if (!player.isOnline() || PlayerWrapper.getInstanceOptional(player).orElse(null) != wrapper) return false;
        if (error != null) {
            MusicBox.getInstance().getLogger().log(Level.WARNING, "Favorite songs for " + player.getUniqueId(), error);
            MessageUtils.send(player, Lang.OPERATION_FAILED);
            return false;
        }
        return ready(player);
    }

    @Override public String getName() { return Lang.FAVORITE_TITLE.toString(); }
    @Override public String getNameId() { return "FAVORITES"; }
    @Override public List<MusicBoxSongContainer> getSubContainers() { return List.of(); }
    @Override public SubSongContainer getParentContainer() { return null; }

    @Override
    public ItemStack getItemStack(List<String> lore) {
        return ItemUtils.createStack(Material.NETHER_STAR, getName(), lore);
    }

    @Override
    public List<MusicBoxSong> getSongs() {
        return keys.stream().map(MusicBoxSongManager::findSongByHash).flatMap(Optional::stream)
                .filter(song -> !song.shouldUseVanillaJukeboxPlayback()).toList();
    }
}
