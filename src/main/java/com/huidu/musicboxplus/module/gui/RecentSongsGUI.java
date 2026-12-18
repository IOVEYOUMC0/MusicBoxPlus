package com.huidu.musicboxplus.module.gui;

import com.huidu.musicboxplus.common.config.GUIConfigManager;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.EconomyUtils;
import com.huidu.musicboxplus.common.utils.ItemUtils;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.module.gui.layout.LayoutParser;
import com.huidu.musicboxplus.module.gui.minecraft.GUI;
import com.huidu.musicboxplus.module.gui.minecraft.actions.ClickAction;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import com.huidu.musicboxplus.common.config.ButtonMappingConfig;
import com.huidu.musicboxplus.common.config.GUIConfig;

public class RecentSongsGUI {
    private final PlayerWrapper wrapper;
    private final GUIConfigManager configManager;
    private final boolean buyMode;
    private final Runnable backAction;

    public RecentSongsGUI(PlayerWrapper wrapper) {
        this(wrapper, false, null);
    }

    public RecentSongsGUI(PlayerWrapper wrapper, boolean buyMode, Runnable backAction) {
        this.wrapper = wrapper;
        this.configManager = GUIConfigManager.getInstance();
        this.buyMode = buyMode;
        this.backAction = backAction;
    }

    public void openPage(int page) {
        if (this.wrapper == null || this.wrapper.getPlayer() == null) {
            return;
        }
        String layout;
        List<MusicBoxSong> recentSongs = this.wrapper.getRecentSongs();
        if (!this.buyMode) {
            recentSongs = recentSongs.stream().filter(song -> !song.shouldUseVanillaJukeboxPlayback()).toList();
        }
        int indexLimit = this.configManager.getGUIRows("recent-songs") * 9;
        layout = this.configManager.getGUILayout("recent-songs");
        if (layout != null && !layout.isEmpty()) {
            int count = 0;
            GUIConfig guiConfig = this.configManager.getGUIConfig("recent-songs");
            char songChar = guiConfig.getButtonMapping().getSongs();
            for (char c : layout.toCharArray()) {
                if (c != songChar) continue;
                ++count;
            }
            if (count > 0) {
                indexLimit = count;
            }
        }
        int lastPage = this.getLastPage(recentSongs, indexLimit);
        int clampedPage = Math.max(0, Math.min(page, lastPage - 1));
        String title = (this.buyMode ? Lang.RECENT_SONGS_BUY_TITLE : Lang.RECENT_SONGS_TITLE)
                .toString("{page}", String.valueOf(clampedPage + 1), "{last_page}", String.valueOf(lastPage));
        GUI gui = new GUI(title, this.configManager.getGUIRows("recent-songs"));
        LayoutParser layoutParser = new LayoutParser(gui, "recent-songs");
        GUIConfig guiConfig = this.configManager.getGUIConfig("recent-songs");
        ButtonMappingConfig mapping = guiConfig.getButtonMapping();
        if (this.backAction != null) {
            layoutParser.registerSimpleButton(mapping.getBack(), "back", this.backAction);
        } else {
            layoutParser.registerPlayerButton(mapping.getBack(), "back", p -> GUIActions.openDefaultInventory(this.wrapper));
        }
        if (clampedPage > 0) {
            int prevPage = clampedPage - 1;
            layoutParser.registerSimpleButton(mapping.getPrevious(), "previous", () -> this.openPage(prevPage));
        }
        if (lastPage - 1 > clampedPage) {
            int nextPage = clampedPage + 1;
            layoutParser.registerSimpleButton(mapping.getNext(), "next", () -> this.openPage(nextPage));
        }
        if (layout != null && !layout.isEmpty()) {
            layoutParser.parseAndApply(layout);
        }
        int skipElements = clampedPage * indexLimit;
        List<Integer> songSlots = layoutParser.getSlotsForChar(mapping.getSongs());
        int itemIndex = skipElements;
        // Hoisted out of the slot loop: the lore template is per-page constant (only {price} is
        // substituted per slot), and this loop runs once per song slot.
        List<String> shopLoreTemplate = this.buyMode
                ? GUIConfigManager.getInstance().getShopLoreConfig().getShopLore() : List.of();
        for (int slot : songSlots) {
            if (itemIndex >= recentSongs.size()) break;
            MusicBoxSong song = recentSongs.get(itemIndex);
            ++itemIndex;
            ItemStack stack = song.getSongStack(null, null, false);
            if (this.buyMode) {
                double price = EconomyUtils.getDiscPrice();
                List<String> lore = new java.util.ArrayList<>();
                for (String line : shopLoreTemplate) {
                    lore.add(line.replace("{price}", EconomyUtils.formatAmount(price)));
                }
                stack = ItemUtils.addLore(stack, lore);
                gui.addItem(slot, stack, new ClickAction(() -> GUIActions.playerBuyMusic(this.wrapper, song)));
                continue;
            }
            gui.addItem(slot, stack, new ClickAction(() -> this.wrapper.play(song)));
        }
        gui.open(this.wrapper.getPlayer());
    }

    private int getLastPage(List<MusicBoxSong> recentSongs, int slotsPerPage) {
        if (recentSongs.isEmpty()) {
            return 1;
        }
        return Math.max(1, (int)Math.ceil((double)recentSongs.size() / (double) Math.max(1, slotsPerPage)));
    }
}
