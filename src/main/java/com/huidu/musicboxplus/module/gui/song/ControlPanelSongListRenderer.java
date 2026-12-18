package com.huidu.musicboxplus.module.gui.song;

import com.huidu.musicboxplus.api.player.IPlayList;
import com.huidu.musicboxplus.api.song.MusicBoxSong;
import com.huidu.musicboxplus.common.config.GUIConfigManager;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.core.player.playlist.QueuedPlaylist;
import com.huidu.musicboxplus.core.playback.SongUtils;
import com.huidu.musicboxplus.module.gui.layout.LayoutParser;
import com.huidu.musicboxplus.module.gui.minecraft.GUI;
import com.huidu.musicboxplus.module.gui.minecraft.actions.ClickAction;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import com.huidu.musicboxplus.common.config.ButtonMappingConfig;
import com.huidu.musicboxplus.common.config.GUIConfig;

final class ControlPanelSongListRenderer {
    private ControlPanelSongListRenderer() {
    }

    static void render(
        GUI gui,
        LayoutParser layoutParser,
        GUIConfigManager configManager,
        IPlayList list,
        boolean canSwitch,
        Consumer<MusicBoxSong> onSelect,
        Runnable onQueueChanged
    ) {
        if (list == null || list.getCurrent() == null) {
            GUIConfig guiConfig = configManager.getGUIConfig("control-panel");
            ButtonMappingConfig mapping = guiConfig.getButtonMapping();
            List<Integer> songSlots = layoutParser.getSlotsForChar(mapping.getSongList());
            if (songSlots.isEmpty()) {
                songSlots = IntStream.range(9, 18).boxed().toList();
            }
            for (int slot : songSlots) {
                gui.addItem(slot, null, null);
            }
            return;
        }

        List<? extends MusicBoxSong> prev = list.getPrevSongs(4);
        Collections.reverse(prev);
        List<? extends MusicBoxSong> next = list.getNextSongs(4);
        MusicBoxSong currentSong = list.getCurrent();
        QueuedPlaylist queue = list instanceof QueuedPlaylist pendingQueue ? pendingQueue : null;
        List<MusicBoxSong> pending = queue == null ? List.of() : queue.pending();
        GUIConfig guiConfig = configManager.getGUIConfig("control-panel");
        ButtonMappingConfig mapping = guiConfig.getButtonMapping();
        List<Integer> songSlots = layoutParser.getSlotsForChar(mapping.getSongList());
        if (songSlots.isEmpty()) {
            songSlots = IntStream.range(9, 18).boxed().toList();
        }
        for (int slot : songSlots) {
            gui.addItem(slot, null, null);
        }
        int midIndex = songSlots.size() / 2;
        int startFrom = midIndex - prev.size();
        for (int i = 0; i < prev.size(); i++) {
            int index = i + startFrom;
            if (index >= 0 && index < songSlots.size()) {
                MusicBoxSong song = prev.get(i);
                addDiscItem(gui, songSlots.get(index), song, false, list.getSongNum(song), canSwitch, onSelect);
            }
        }
        if (midIndex < songSlots.size()) {
            addDiscItem(gui, songSlots.get(midIndex), currentSong, true, list.getSongNum(currentSong), canSwitch, onSelect);
        }
        for (int i = 0; i < next.size(); i++) {
            int index = i + midIndex + 1;
            if (index < songSlots.size()) {
                MusicBoxSong song = next.get(i);
                if (queue != null && i < pending.size() && canSwitch) {
                    int queueIndex = i;
                    ItemStack item = song.getSongStack(null, SongUtils.getSongName(-1, song, false),
                            List.of(Lang.QUEUE_REMOVE_HINT.toString()), false);
                    gui.addItem(songSlots.get(index), item, new ClickAction(event -> onSelect.accept(song), event -> {
                        boolean changed = event.isShiftClick()
                                ? queue.moveToFront(queueIndex, song) : queue.remove(queueIndex, song);
                        if (changed) {
                            onQueueChanged.run();
                        }
                    }));
                } else {
                    addDiscItem(gui, songSlots.get(index), song, false, list.getSongNum(song), canSwitch, onSelect);
                }
            }
        }
    }

    private static void addDiscItem(
        GUI gui,
        int index,
        MusicBoxSong song,
        boolean playNow,
        int songNum,
        boolean canSwitch,
        Consumer<MusicBoxSong> onSelect
    ) {
        ItemStack item = song.getSongStack(null, SongUtils.getSongName(songNum, song, playNow), null, playNow);
        ClickAction action = canSwitch && onSelect != null ? new ClickAction(() -> onSelect.accept(song)) : null;
        gui.addItem(index, item, action);
    }
}
