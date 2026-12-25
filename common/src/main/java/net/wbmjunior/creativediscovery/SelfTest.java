package net.wbmjunior.creativediscovery;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.wbmjunior.creativediscovery.data.UnlockStore;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.storage.LevelResource;
import net.wbmjunior.creativediscovery.network.DiscoveriesPayload;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Used only by the build server: when CD_SELFTEST is set, the server checks that the creative-slot
 * hook landed and that discoveries save and load, then plays the challenge settings out with a test
 * player (see {@link PlayTest}), logs the result and shuts down. Normal servers never run it.
 */
final class SelfTest {
    private SelfTest() {}

    static boolean enabled() {
        return System.getenv("CD_SELFTEST") != null;
    }

    /** Stop waiting after this long, so a stuck test fails instead of hanging the build. */
    private static final int MAX_TICKS = 20 * 120;

    private static List<String> failures;
    private static PlayTest playTest;
    private static int ticks;

    static void run(MinecraftServer server) {
        failures = new ArrayList<>();
        try {
            check(failures, "net.minecraft.server.network.ServerGamePacketListenerImpl", "checkDiscovered");
            check(failures, "net.minecraft.world.entity.player.Player", "fallDamage");
            check(failures, "net.minecraft.world.entity.EntitySelector", "hurtableCreative");
            if (classExists("net.fabricmc.loader.api.FabricLoader")) {
                check(failures, "net.minecraft.server.level.ServerPlayer", "beforeDeathDrops");
            }

            UUID tester = new UUID(1L, 2L);
            String oak = "minecraft:oak_log";
            if (!BuiltInRegistries.ITEM.containsKey(Identifier.parse(oak))) failures.add("no oak_log in the item registry");
            if (!Discovery.id(BuiltInRegistries.ITEM.getValue(Identifier.parse(oak))).equals(oak)) failures.add("item id");
            UnlockStore.reset(tester);
            if (UnlockStore.has(tester, oak)) failures.add("reset kept an item");
            if (!UnlockStore.add(tester, oak)) failures.add("add");
            if (UnlockStore.add(tester, oak)) failures.add("add twice");
            UnlockStore.save();
            UnlockStore.close();
            UnlockStore.open(server);
            if (!UnlockStore.has(tester, oak)) failures.add("discoveries were not saved");
            if (Discovery.totalItems() < 1000) failures.add("only " + Discovery.totalItems() + " items");
            UnlockStore.reset(tester);
            UnlockStore.save();
            brokenFiles(server, failures);
            bigLists(failures);
            playTest = new PlayTest(server, failures);
        } catch (Throwable t) {
            CreativeDiscovery.LOG.error("Self-test error", t);
            failures.add(t.toString());
            finish(server);
        }
    }

    /** Runs every server tick while the self-test is on. */
    static void tick(MinecraftServer server) {
        if (playTest == null) return;
        playTest.tick();
        if (playTest.finished()) {
            playTest = null;
            finish(server);
        } else if (++ticks > MAX_TICKS) {
            failures.add("play test took longer than " + MAX_TICKS + " ticks");
            playTest = null;
            finish(server);
        }
    }

    private static void finish(MinecraftServer server) {
        if (failures.isEmpty()) {
            CreativeDiscovery.LOG.info("CD SELFTEST PASSED");
        } else {
            CreativeDiscovery.LOG.error("CD SELFTEST FAILED: {}", failures);
        }
        server.halt(false);
    }

    /**
     * A file that can't be read (a crash mid-write on a disk without atomic moves, or a typo in a
     * hand edit) must be set aside, not overwritten by the next save with an empty list.
     */
    private static void brokenFiles(MinecraftServer server, List<String> failures) throws IOException {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve(CreativeDiscovery.MOD_ID);
        UnlockStore.close();
        Files.writeString(dir.resolve("discoveries.json"), "{\"players\": {\"broken");
        UnlockStore.open(server);
        UnlockStore.save();
        if (!keptCopy(dir, "discoveries.json")) failures.add("a broken discoveries.json was overwritten, losing every discovery in it");
        Files.writeString(dir.resolve("config.json"), "{\"enabled\": true, broken");
        UnlockStore.config().creativeTakesDamage = false; // the setting the world runs with, unlike the default
        UnlockStore.reloadConfig();
        if (UnlockStore.config().creativeTakesDamage) failures.add("/discovery reload with a typo in config.json switched every setting to its default");
        if (!Files.readString(dir.resolve("config.json")).contains("broken")) failures.add("/discovery reload overwrote a config.json with a typo");
        Files.writeString(dir.resolve("config.json"), "{}");
        UnlockStore.reloadConfig();
        handEditedIds(server, dir, failures);
        try (var files = Files.list(dir)) {
            for (Path file : files.toList()) {
                if (file.getFileName().toString().contains(".broken")) Files.delete(file);
            }
        }
        UnlockStore.reloadConfig();
        UnlockStore.save();
    }

    /** Ids typed by hand: a comma after the last one reads as an empty entry, and people leave out "minecraft:". */
    private static void handEditedIds(MinecraftServer server, Path dir, List<String> failures) throws IOException {
        UUID tester = new UUID(1L, 3L);
        Files.writeString(dir.resolve("config.json"), "{\"startingItems\": [\"minecraft:dirt\", \"Stone\", \"not an id\", ]}");
        UnlockStore.reloadConfig();
        UnlockStore.reset(tester);
        List<String> known = new ArrayList<>(UnlockStore.view(tester));
        if (!known.equals(List.of("minecraft:dirt", "minecraft:stone"))) failures.add("hand-edited startingItems were read as " + known);
        UnlockStore.close();
        Files.writeString(dir.resolve("discoveries.json"), "{\"players\": {\"" + tester + "\": [\"minecraft:dirt\", \"removedmod:widget\", ]}}");
        UnlockStore.open(server);
        known = new ArrayList<>(UnlockStore.view(tester));
        if (!known.equals(List.of("minecraft:dirt", "removedmod:widget"))) failures.add("a hand-edited discoveries.json was read as " + known);
        UnlockStore.reset(tester);
        Files.writeString(dir.resolve("config.json"), "{}");
        renamedItems(server, dir, tester, failures);
    }

    /** A world brought over from 1.21.1 must keep what was found there, under the names items have now. */
    private static void renamedItems(MinecraftServer server, Path dir, UUID tester, List<String> failures) throws IOException {
        UnlockStore.close();
        Files.writeString(dir.resolve("discoveries.json"), "{\"players\": {\"" + tester
                + "\": [\"minecraft:dirt\", \"minecraft:chain\", \"minecraft:ocean_explorer_map\", \"minecraft:turtle_scute\"]}}");
        UnlockStore.open(server);
        List<String> known = new ArrayList<>(UnlockStore.view(tester));
        List<String> expected = new ArrayList<>(List.of("minecraft:dirt", "minecraft:iron_chain", "minecraft:ocean_explorer_map", "minecraft:turtle_scute"));
        String map = "minecraft:ocean_monument_map";
        if (BuiltInRegistries.ITEM.containsKey(Identifier.parse(map))) expected.set(2, map);
        if (!known.equals(expected)) failures.add("discoveries from an older world were read as " + known);
        UnlockStore.reset(tester);
        Files.writeString(dir.resolve("config.json"), "{\"startingItems\": [\"chain\"]}");
        UnlockStore.reloadConfig();
        UnlockStore.reset(tester);
        known = new ArrayList<>(UnlockStore.view(tester));
        if (!known.equals(List.of("minecraft:iron_chain"))) failures.add("a starting item under its old name was read as " + known);
        Files.writeString(dir.resolve("config.json"), "{}");
    }

    private static boolean keptCopy(Path dir, String name) throws IOException {
        try (var files = Files.list(dir)) {
            return files.anyMatch(file -> {
                String fileName = file.getFileName().toString();
                if (!fileName.startsWith(name) || fileName.equals(name) || fileName.endsWith(".tmp")) return false;
                try {
                    return Files.readString(file).contains("broken");
                } catch (IOException e) {
                    return false;
                }
            });
        }
    }

    /** Fabric API drops a player whose mod packet is over 1 MiB. */
    private static final int PACKET_LIMIT = 1024 * 1024;

    /**
     * A very large modpack's full list (40,000 ids, about 1.3 MB) must reach the player in parts under
     * the limit, the first replacing what their game has and the rest adding to it.
     */
    private static void bigLists(List<String> failures) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 40_000; i++) ids.add(String.format("examplemod:some_item_name_%05d", i));
        List<DiscoveriesPayload> parts = Discovery.fullList(true, ids);
        List<String> received = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            DiscoveriesPayload part = parts.get(i);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            DiscoveriesPayload.STREAM_CODEC.encode(buf, part);
            if (buf.readableBytes() >= PACKET_LIMIT) failures.add("a discovery list packet is " + buf.readableBytes() + " bytes");
            buf.release();
            if (part.replace() != (i == 0)) failures.add("only the first part of a list should replace the old one");
            received.addAll(part.itemIds());
        }
        if (parts.size() < 2) failures.add("a 40,000-item list went out as one packet");
        if (!received.equals(ids)) failures.add("a list split into parts lost or reordered ids");
        List<DiscoveriesPayload> empty = Discovery.fullList(true, List.of());
        if (empty.size() != 1 || !empty.get(0).replace()) failures.add("an empty list must still clear the player's game");
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static void check(List<String> failures, String className, String handler) throws ClassNotFoundException {
        for (Method method : Class.forName(className).getDeclaredMethods()) {
            if (method.getName().contains(handler)) return;
        }
        failures.add(className + " " + handler);
    }
}
