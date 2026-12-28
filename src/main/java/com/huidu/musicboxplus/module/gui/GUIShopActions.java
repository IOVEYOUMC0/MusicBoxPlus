package com.huidu.musicboxplus.module.gui;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.common.config.GUIConfigManager;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.EconomyUtils;
import com.huidu.musicboxplus.common.utils.ItemUtils;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.StringUtils;
import com.huidu.musicboxplus.core.playback.PlayerWrapper;
import com.huidu.musicboxplus.core.song.MusicBoxSong;
import com.huidu.musicboxplus.core.song.songContainers.types.FullSongContainer;
import com.huidu.musicboxplus.module.gui.minecraft.GUI;
import com.huidu.musicboxplus.module.gui.minecraft.actions.ClickAction;
import com.huidu.musicboxplus.module.gui.song.SongContainerGUI;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.huidu.musicboxplus.common.config.HotbarButtonConfig;
import com.huidu.musicboxplus.common.config.ShopContainerPurchaseConfirmConfig;
import com.huidu.musicboxplus.common.config.ShopLoreConfig;

final class GUIShopActions {
    private GUIShopActions() {
    }

    static void playerBuyMusic(Logger logger, PlayerWrapper wrapper, MusicBoxSong musicBoxSong) {
        if (wrapper == null || musicBoxSong == null) {
            logger.warning("Invalid parameters for playerBuyMusic");
            return;
        }
        Player player = wrapper.getPlayer();
        if (player == null) {
            logger.warning("Player is null for wrapper");
            return;
        }
        purchase(logger, player, List.of(musicBoxSong), EconomyUtils.getDiscPrice(), false);
    }

    private static void purchase(Logger logger, Player player, List<MusicBoxSong> songs,
                                 double unitPrice, boolean bundle) {
        UUID id = UUID.randomUUID();
        try {
            if (EconomyUtils.cannotBuy(player, DiscCheckout.amount(unitPrice, songs.size()))) {
                return;
            }
            DiscReceipt receipt = new DiscReceipt(MusicBox.getInstance().getDataFolder().toPath()
                    .resolve("purchase-journal").resolve("catalog"), id, player.getUniqueId(),
                    songs.stream().map(MusicBoxSong::getHash).toList(), logger);
            DiscCheckout.Result result = DiscCheckout.purchase(songs, unitPrice, MusicBoxSong::getSongStack,
                    amount -> EconomyUtils.withdrawRequired(player, amount),
                    disc -> deliver(player, disc, logger, id),
                    amount -> EconomyUtils.depositPlayer(player, amount), receipt::append);
            if (result.failure() != null) {
                logger.log(Level.WARNING, "Disc purchase " + id + " for " + player.getUniqueId()
                        + " reached " + result.phase(), result.failure());
            }
            if (result.phase() == DiscCheckout.Phase.DECLINED) {
                MessageUtils.send(player, Lang.ERROR, "{message}", Lang.PAYMENT_FAILED.toString());
            } else if (result.phase() != DiscCheckout.Phase.COMPLETE) {
                logger.severe("Check disc purchase " + id + " in purchase-journal/catalog with the economy logs. "
                        + "Buyer=" + player.getUniqueId() + ", phase=" + result.phase()
                        + ", charged total requested=" + result.total() + ", refund requested=" + result.refund());
                MessageUtils.send(player, Lang.PURCHASE_REVIEW_REQUIRED, "{id}", id.toString());
            } else if (result.delivered() == 0) {
                MessageUtils.send(player, result.failure() == null ? Lang.NO_INVENTORY_SPACE : Lang.ERROR_OCCURRED);
                if (result.refund() > 0) {
                    MessageUtils.send(player, Lang.PURCHASE_REFUNDED);
                }
            } else if (!bundle) {
                MessageUtils.send(player, Lang.DISC_PURCHASED, "{disc}", songs.getFirst().getName());
            } else if (result.delivered() < songs.size()) {
                MessageUtils.send(player, Lang.BUY_CONTAINER_PARTIAL,
                        "{count}", String.valueOf(result.delivered()), "{total}", String.valueOf(songs.size()),
                        "{price}", EconomyUtils.formatAmount(DiscCheckout.amount(unitPrice, result.delivered())),
                        "{refund}", EconomyUtils.formatAmount(result.refund()));
            } else {
                MessageUtils.send(player, Lang.BUY_CONTAINER_SUCCESS,
                        "{count}", String.valueOf(result.delivered()), "{price}", EconomyUtils.formatAmount(result.total()));
            }
        } catch (RuntimeException failure) {
            logger.log(Level.SEVERE, "Disc purchase " + id + " failed for " + player.getUniqueId(), failure);
            MessageUtils.send(player, Lang.ERROR_OCCURRED);
        }
    }

    private static boolean deliver(Player player, ItemStack disc, Logger logger, UUID id) {
        if (!player.isOnline()) return false;
        var inventory = player.getInventory();
        int before = countMatching(inventory.getStorageContents(), disc);
        try {
            // addItem may mutate its argument. Keep the original for the exceptional read-back.
            return inventory.addItem(disc.clone()).isEmpty();
        } catch (RuntimeException failure) {
            logger.log(Level.WARNING, "Checking inventory after a disc delivery exception for " + id, failure);
            return countMatching(inventory.getStorageContents(), disc) > before;
        }
    }

    private static int countMatching(ItemStack[] storage, ItemStack disc) {
        int count = 0;
        for (ItemStack item : storage) {
            if (item != null && item.isSimilar(disc)) count += item.getAmount();
        }
        return count;
    }

    static List<String> playerBuySongLore(Logger logger, Map<String, List<String>> loreCache, ShopLoreConfig shopLoreConfig, MusicBoxSong musicBoxSong) {
        double price = EconomyUtils.getDiscPrice();
        if (musicBoxSong == null) {
            logger.warning("Invalid music box song data provided");
            return replacePrice(shopLoreConfig.getShopLore(), price);
        }
        String cacheKey = "buy_lore_" + price;
        return loreCache.computeIfAbsent(cacheKey, k -> replacePrice(shopLoreConfig.getShopLore(), price));
    }

    static List<String> playerBuyAllContainerLore(Logger logger, Map<String, List<String>> loreCache, FullSongContainer container) {
        if (container == null) {
            logger.warning("Invalid container data provided");
            return new ArrayList<>();
        }
        try {
            int songCount = container.getAllSongCount();
            double totalPrice = DiscCheckout.amount(EconomyUtils.getDiscPrice(), songCount);
            String cacheKey = "buy_container_lore_" + container.getNameId() + "_" + songCount + "_" + totalPrice;
            ShopLoreConfig shopLoreConfig = GUIConfigManager.getInstance().getShopLoreConfig();
            return loreCache.computeIfAbsent(cacheKey, k -> replaceContainerPurchase(
                    shopLoreConfig.getContainerBuyAllLore(),
                    container,
                    songCount,
                    totalPrice
            ));
        } catch (Exception e) {
            logger.severe("Error calculating container price lore: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    static void openBuyAllContainerConfirm(Logger logger, PlayerWrapper playerWrapper, SongContainerGUI.SongGUIData<FullSongContainer> containerData) {
        if (playerWrapper == null || containerData == null || containerData.getData() == null) {
            return;
        }

        Player player = playerWrapper.getPlayer();
        if (player == null) {
            return;
        }

        FullSongContainer container = containerData.getData();
        int songCount = container.getAllSongCount();
        if (songCount <= 0) {
            MessageUtils.send(player, Lang.ERROR, "{message}", Lang.CONTAINER_HAS_NO_SONGS.toString());
            return;
        }

        ShopContainerPurchaseConfirmConfig confirmConfig = GUIConfigManager.getInstance().getShopContainerPurchaseConfirmConfig();
        double totalPrice = DiscCheckout.amount(EconomyUtils.getDiscPrice(), songCount);
        double balance = EconomyUtils.getBalance(player);
        boolean canAfford = balance >= totalPrice;
        String title = replaceContainerPurchase(confirmConfig.getTitle(), container, songCount, totalPrice, balance, Math.max(0D, totalPrice - balance));
        int rows = Math.max(1, Math.min(6, confirmConfig.getLayout().split("\n").length));
        GUI gui = new GUI(title, rows);

        addConfirmButton(gui, confirmConfig, "info", container, songCount, totalPrice, balance, canAfford);
        addConfirmButton(gui, confirmConfig, "price", container, songCount, totalPrice, balance, canAfford);

        String actionButton = canAfford ? "confirm" : "no-money";
        int actionSlot = confirmConfig.getSlotForButton(actionButton);
        if (actionSlot >= 0) {
            HotbarButtonConfig buttonConfig = confirmConfig.getButton(actionButton);
            if (buttonConfig != null) {
                ItemStack item = createConfirmItem(buttonConfig, container, songCount, totalPrice, balance, canAfford);
                AtomicBoolean confirmed = new AtomicBoolean();
                gui.addItem(actionSlot, item, new ClickAction(() -> {
                    if (canAfford) {
                        if (confirmed.compareAndSet(false, true)) {
                            gui.removeItem(actionSlot);
                            buyAllContainer(logger, playerWrapper, container, songCount, totalPrice);
                        }
                    } else {
                        sendNoMoney(player, totalPrice, balance);
                    }
                }));
            }
        }

        int backSlot = confirmConfig.getSlotForButton("back");
        if (backSlot >= 0) {
            HotbarButtonConfig backConfig = confirmConfig.getButton("back");
            if (backConfig != null) {
                gui.addItem(backSlot, createConfirmItem(backConfig, container, songCount, totalPrice, balance, canAfford), new ClickAction(() -> {
                    if (containerData.getGui() != null) {
                        containerData.getGui().openPage(containerData.getPage(), containerData.getParams(), containerData.getGuiType());
                    } else {
                        GUIActions.openShopInventory(playerWrapper);
                    }
                }));
            }
        }

        gui.open(player);
    }

    private static void buyAllContainer(Logger logger, PlayerWrapper playerWrapper, FullSongContainer container,
                                        int quotedCount, double quotedPrice) {
        if (playerWrapper == null || container == null) {
            return;
        }

        Player player = playerWrapper.getPlayer();
        if (player == null) {
            return;
        }

        List<MusicBoxSong> songs = container.getAllSongs();
        if (songs == null || songs.isEmpty()) {
            MessageUtils.send(player, Lang.ERROR, "{message}", Lang.CONTAINER_HAS_NO_SONGS.toString());
            return;
        }

        int songCount = songs.size();
        double pricePerDisc = EconomyUtils.getDiscPrice();
        if (quotedCount != songCount || quotedPrice != DiscCheckout.amount(pricePerDisc, songCount)) {
            MessageUtils.send(player, Lang.BUY_CONTAINER_CHANGED);
            return;
        }

        int emptySlots = countEmptySlots(player);
        if (emptySlots < songCount) {
            MessageUtils.send(player, Lang.BUY_CONTAINER_NO_SPACE,
                "{need}", String.valueOf(songCount),
                "{have}", String.valueOf(emptySlots)
            );
            return;
        }

        purchase(logger, player, songs, pricePerDisc, true);
    }

    private static List<String> replacePrice(List<String> lore, double price) {
        List<String> result = new ArrayList<>();
        for (String line : lore) {
            result.add(line.replace("{price}", EconomyUtils.formatAmount(price)));
        }
        return result;
    }

    private static void addConfirmButton(GUI gui, ShopContainerPurchaseConfirmConfig confirmConfig, String buttonName,
            FullSongContainer container, int songCount, double totalPrice, double balance, boolean canAfford) {
        int slot = confirmConfig.getSlotForButton(buttonName);
        if (slot < 0) {
            return;
        }
        HotbarButtonConfig buttonConfig = confirmConfig.getButton(buttonName);
        if (buttonConfig == null) {
            return;
        }
        gui.addItem(slot, createConfirmItem(buttonConfig, container, songCount, totalPrice, balance, canAfford), new ClickAction(() -> {}));
    }

    private static ItemStack createConfirmItem(HotbarButtonConfig config, FullSongContainer container,
            int songCount, double totalPrice, double balance, boolean canAfford) {
        double need = Math.max(0D, totalPrice - balance);
        List<String> lore = replaceContainerPurchase(config.getLore(), container, songCount, totalPrice, balance, need);
        String name = replaceContainerPurchase(config.getName(), container, songCount, totalPrice, balance, need);
        return ItemUtils.createStack(config.getMaterial(), name, lore, config.getCustomModelData(), config.getItemModel(), config.getCraftEngineItem());
    }

    private static List<String> replaceContainerPurchase(List<String> lore, FullSongContainer container, int songCount, double totalPrice) {
        return replaceContainerPurchase(lore, container, songCount, totalPrice, 0D, totalPrice);
    }

    private static List<String> replaceContainerPurchase(List<String> lore, FullSongContainer container,
            int songCount, double totalPrice, double balance, double need) {
        List<String> result = new ArrayList<>();
        for (String line : lore) {
            result.add(replaceContainerPurchase(line, container, songCount, totalPrice, balance, need));
        }
        return StringUtils.t(result);
    }

    private static String replaceContainerPurchase(String text, FullSongContainer container,
            int songCount, double totalPrice, double balance, double need) {
        return text
                .replace("{folder}", container.getName())
                .replace("{name}", container.getName())
                .replace("{count}", String.valueOf(songCount))
                .replace("{price}", EconomyUtils.formatAmount(totalPrice))
                .replace("{balance}", EconomyUtils.formatAmount(balance))
                .replace("{need}", EconomyUtils.formatAmount(need));
    }

    private static void sendNoMoney(Player player, double totalPrice, double balance) {
        MessageUtils.send(player, Lang.BUY_CONTAINER_NO_MONEY,
                "{price}", EconomyUtils.formatAmount(totalPrice),
                "{balance}", EconomyUtils.formatAmount(balance),
                "{need}", EconomyUtils.formatAmount(totalPrice - balance)
        );
    }

    private static int countEmptySlots(Player player) {
        int count = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item == null || item.getType() == Material.AIR) {
                count++;
            }
        }
        return count;
    }
}
