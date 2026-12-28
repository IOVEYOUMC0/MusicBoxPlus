package com.huidu.musicboxplus.common.utils.nbt;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import com.huidu.musicboxplus.MusicBox;

public final class ItemNbt {

    // NamespacedKey runs regex validation per construction; cache the few keys used.
    private static final Map<String, NamespacedKey> KEY_CACHE = new ConcurrentHashMap<>();

    private ItemNbt() {
    }

    private static NamespacedKey key(String key) {
        return KEY_CACHE.computeIfAbsent(key, k -> new NamespacedKey(MusicBox.getInstance(), k));
    }

    // Writes into an already-fetched meta so the song-stack render builds one meta and sets it
    // once, rather than doing a clone plus a meta round trip per key.
    public static void set(ItemMeta meta, String key, int value) {
        meta.getPersistentDataContainer().set(key(key), PersistentDataType.INTEGER, value);
    }

    public static void setSongId(ItemMeta meta, java.util.UUID id) {
        meta.getPersistentDataContainer().set(key("song_uuid"), PersistentDataType.STRING, id.toString());
    }

    public static String getSongId(ItemMeta meta) {
        return meta.getPersistentDataContainer().get(key("song_uuid"), PersistentDataType.STRING);
    }

    // Meta-based read for the same reason: findByItem scans chests and would otherwise clone the
    // meta once per key checked.
    //
    // 0 is returned for "no tag" AND for a tag whose value is 0 -- song hashes are plain integers and
    // 0 is a valid one. Callers that must tell the two apart use getOptional().
    public static int get(ItemMeta meta, String key) {
        Integer value = meta.getPersistentDataContainer().get(key(key), PersistentDataType.INTEGER);
        return value != null ? value : 0;
    }

    // Null when the tag is absent, the stored value otherwise (including a stored 0).
    public static Integer getOptional(ItemMeta meta, String key) {
        return meta.getPersistentDataContainer().get(key(key), PersistentDataType.INTEGER);
    }
}
