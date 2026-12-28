package net.wbmjunior.creativediscovery.data;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.wbmjunior.creativediscovery.CreativeDiscovery;
import net.wbmjunior.creativediscovery.util.ItemIds;
import net.wbmjunior.creativediscovery.util.JsonFiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who has discovered what, for the world that is running. Saved to world/creativediscovery/discoveries.json.
 * Item ids are kept as strings in the order they were found, so the file is easy to read and edit.
 */
public final class UnlockStore {
    /** The key used for everyone when discoveries are shared. */
    public static final UUID SHARED = new UUID(0L, 0L);

    private static final Map<UUID, LinkedHashSet<String>> UNLOCKS = new HashMap<>();
    private static DiscoveryConfig config = new DiscoveryConfig();
    private static Path directory;
    private static boolean dirty;

    private UnlockStore() {}

    /** Saved form of the discoveries file. */
    private static final class SavedFile {
        Map<String, List<String>> players = new LinkedHashMap<>();
    }

    public static void open(MinecraftServer server) {
        UNLOCKS.clear();
        directory = server.getWorldPath(LevelResource.ROOT).resolve(CreativeDiscovery.MOD_ID);
        Path settings = directory.resolve("config.json");
        config = JsonFiles.read(settings, DiscoveryConfig.class, DiscoveryConfig::new).sanitized();
        JsonFiles.write(settings, config);
        SavedFile saved = JsonFiles.read(directory.resolve("discoveries.json"), SavedFile.class, SavedFile::new);
        if (saved.players != null) {
            saved.players.forEach((key, ids) -> {
                try {
                    UNLOCKS.put(UUID.fromString(key), new LinkedHashSet<>(ItemIds.clean(ids, "discoveries.json")));
                } catch (IllegalArgumentException e) {
                    CreativeDiscovery.LOG.warn("Skipping a bad player id in discoveries.json: {}", key);
                }
            });
        }
        dirty = false;
    }

    /**
     * Reads config.json again, and writes it back so new settings show up in the file with their defaults.
     * Returns false, and changes neither the settings nor the file, when the file has a mistake in it.
     */
    public static boolean reloadConfig() {
        if (directory == null) return false;
        Path file = directory.resolve("config.json");
        if (Files.exists(file)) {
            DiscoveryConfig read = JsonFiles.readOrNull(file, DiscoveryConfig.class);
            if (read == null) return false;
            config = read.sanitized();
        } else {
            config = new DiscoveryConfig();
        }
        JsonFiles.write(file, config);
        return true;
    }

    public static void close() {
        save();
        UNLOCKS.clear();
        directory = null;
        config = new DiscoveryConfig();
    }

    public static DiscoveryConfig config() {
        return config;
    }

    public static void saveIfDirty() {
        if (dirty) save();
    }

    public static void save() {
        if (directory == null) return;
        SavedFile out = new SavedFile();
        UNLOCKS.forEach((key, ids) -> out.players.put(key.toString(), new ArrayList<>(ids)));
        JsonFiles.write(directory.resolve("discoveries.json"), out);
        dirty = false;
    }

    private static LinkedHashSet<String> set(UUID key) {
        return UNLOCKS.computeIfAbsent(key, k -> new LinkedHashSet<>(config.startingItems));
    }

    public static boolean has(UUID key, String itemId) {
        return set(key).contains(itemId);
    }

    /** Returns true if this was a new discovery. */
    public static boolean add(UUID key, String itemId) {
        boolean added = set(key).add(itemId);
        if (added) dirty = true;
        return added;
    }

    public static boolean remove(UUID key, String itemId) {
        boolean removed = set(key).remove(itemId);
        if (removed) dirty = true;
        return removed;
    }

    public static int addAll(UUID key, Iterable<String> itemIds) {
        int added = 0;
        LinkedHashSet<String> set = set(key);
        for (String id : itemIds) {
            if (set.add(id)) added++;
        }
        if (added > 0) dirty = true;
        return added;
    }

    /** Clears a player's discoveries back to the starting items. */
    public static void reset(UUID key) {
        UNLOCKS.put(key, new LinkedHashSet<>(config.startingItems));
        dirty = true;
    }

    public static Set<String> view(UUID key) {
        return Collections.unmodifiableSet(set(key));
    }

    public static int count(UUID key) {
        return set(key).size();
    }
}
