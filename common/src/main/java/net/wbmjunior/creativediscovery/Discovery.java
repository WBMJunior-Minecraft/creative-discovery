package net.wbmjunior.creativediscovery;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.wbmjunior.creativediscovery.data.UnlockStore;
import net.wbmjunior.creativediscovery.network.DiscoveriesPayload;
import net.wbmjunior.creativediscovery.network.Network;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The rules. Anything a player really holds counts as discovered: an item they picked from a block
 * (in creative, the server hands it over), crafted, smelted, picked up, or took from a chest.
 * Only the creative screen's "give me this item" packet is checked, and it is refused for items
 * the player hasn't discovered.
 *
 * Everything here is for creative mode only. A player in survival or adventure plays the game as
 * vanilla does: what they pick up isn't counted, and dying keeps the normal drops.
 */
public final class Discovery {
    private Discovery() {}

    public static boolean enabled() {
        return UnlockStore.config().enabled;
    }

    /** Whose discoveries a player uses: their own, or everyone's when discoveries are shared. */
    public static UUID key(ServerPlayer player) {
        return UnlockStore.config().sharedDiscoveries ? UnlockStore.SHARED : player.getUUID();
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static String id(ItemStack stack) {
        return id(stack.getItem());
    }

    /** How many items exist, so messages can say "12 of 1,500". Air isn't an item you can find. */
    public static int totalItems() {
        return Math.max(0, BuiltInRegistries.ITEM.keySet().size() - 1);
    }

    /** True for a player the rules apply to: creative mode, in a world with the rules on. */
    public static boolean applies(ServerPlayer player) {
        return enabled() && player.isCreative();
    }

    /**
     * Counts everything a creative player now holds as discovered. Cheap enough to run every tick.
     * Items held in survival count once the player switches to creative while still holding them.
     */
    public static void scan(ServerPlayer player) {
        if (!applies(player)) return;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            discover(player, inventory.getItem(slot));
        }
        discover(player, player.containerMenu.getCarried());
    }

    /** Marks one item as discovered. Returns true if it was new. */
    public static boolean discover(ServerPlayer player, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String id = id(stack);
        if (!UnlockStore.add(key(player), id)) return false;
        announce(player, stack);
        sendToEveryoneSharing(player, new DiscoveriesPayload(true, false, List.of(id)));
        return true;
    }

    /**
     * Called when a creative player's game asks the server to put an item in their inventory (or drop it).
     * Returns false to refuse.
     */
    public static boolean allowCreativeItem(ServerPlayer player, ItemStack stack) {
        if (!enabled() || stack.isEmpty()) return true;
        // Count what they already hold first: moving an item around inside the creative screen
        // also arrives as this packet, and the item must not be refused just because the
        // tick scan hasn't seen it yet.
        scan(player);
        return UnlockStore.has(key(player), id(stack));
    }

    /** Tells the player once in a while that an item is still undiscovered, without spamming. */
    public static void refuse(ServerPlayer player, ItemStack stack) {
        player.sendSystemMessage(Component.literal("Not discovered yet: ")
                .withStyle(ChatFormatting.RED)
                .append(stack.getHoverName().copy().withStyle(ChatFormatting.WHITE)), true);
        // The player's game already shows the item in the slot; send the real inventory back.
        player.inventoryMenu.sendAllDataToRemote();
        player.containerMenu.sendAllDataToRemote();
    }

    private static void announce(ServerPlayer player, ItemStack stack) {
        if (!UnlockStore.config().announceDiscoveries) return;
        int found = UnlockStore.count(key(player));
        Component message = Component.literal("Discovered: ").withStyle(ChatFormatting.GOLD)
                .append(stack.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(String.format(Locale.ROOT, "  (%,d of %,d)", found, totalItems()))
                        .withStyle(ChatFormatting.GRAY));
        if (UnlockStore.config().sharedDiscoveries) {
            for (ServerPlayer other : server(player).getPlayerList().getPlayers()) {
                if (other.isCreative()) other.sendSystemMessage(message, true);
            }
        } else if (player.isCreative()) {
            player.sendSystemMessage(message, true);
        }
    }

    /**
     * Runs as a player dies, before their items drop. Only creative deaths count: a player who dies
     * in survival or adventure keeps every discovery and drops their items as usual.
     * Depending on the world's rules it forgets every
     * item they were carrying, then some random discoveries on top. Forgotten items are taken out of
     * the inventory so they don't drop: picking them back up would unlock them again.
     * Starting items are never forgotten.
     */
    public static void onDeath(ServerPlayer player) {
        if (!applies(player)) return;
        var config = UnlockStore.config();
        UUID key = key(player);
        Set<String> keep = new HashSet<>(config.startingItems);
        Set<String> forgotten = new LinkedHashSet<>();
        if (config.forgetCarriedOnDeath) {
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty()) forgotten.add(id(stack));
            }
            ItemStack carried = player.containerMenu.getCarried();
            if (!carried.isEmpty()) forgotten.add(id(carried));
        }
        if (config.forgetOnDeath > 0) {
            List<String> rest = new ArrayList<>(UnlockStore.view(key));
            rest.removeAll(forgotten);
            rest.removeAll(keep);
            Collections.shuffle(rest, ThreadLocalRandom.current());
            forgotten.addAll(rest.subList(0, Math.min(config.forgetOnDeath, rest.size())));
        }
        forgotten.removeAll(keep);
        if (forgotten.isEmpty()) return;
        forget(server(player), key, forgotten, true);
        List<Component> names = new ArrayList<>();
        for (String id : forgotten) {
            if (names.size() == MAX_NAMES_LISTED) break;
            names.add(displayName(id));
        }
        var message = Component.literal("You forgot " + forgotten.size() + (forgotten.size() == 1 ? " item: " : " items: "))
                .withStyle(ChatFormatting.RED)
                .append(join(names));
        int unnamed = forgotten.size() - names.size();
        if (unnamed > 0) message.append(Component.literal(" and " + unnamed + " more").withStyle(ChatFormatting.GRAY));
        for (ServerPlayer affected : playersUsing(server(player), key)) {
            if (affected.isCreative()) affected.sendSystemMessage(message);
        }
    }

    private static final int MAX_NAMES_LISTED = 10;

    /**
     * Takes items off a discovery list. Copies the affected players still hold are removed too,
     * or the next inventory check would count them as found again.
     */
    public static void forget(MinecraftServer server, UUID key, Collection<String> itemIds) {
        forget(server, key, itemIds, false);
    }

    /**
     * With creativeOnly, copies are only taken from players in creative mode, so a creative death
     * in a shared world never empties a survival teammate's inventory.
     */
    private static void forget(MinecraftServer server, UUID key, Collection<String> itemIds, boolean creativeOnly) {
        Set<String> ids = new HashSet<>(itemIds);
        for (String id : ids) UnlockStore.remove(key, id);
        for (ServerPlayer player : playersUsing(server, key)) {
            if (!creativeOnly || player.isCreative()) removeFromInventory(player, ids);
            sync(player);
        }
    }

    /** Starts a discovery list over from the world's starting items. */
    public static void reset(MinecraftServer server, UUID key) {
        Set<String> known = new HashSet<>(UnlockStore.view(key));
        UnlockStore.reset(key);
        known.removeAll(UnlockStore.view(key));
        for (ServerPlayer player : playersUsing(server, key)) {
            removeFromInventory(player, known);
            sync(player);
        }
    }

    private static void removeFromInventory(ServerPlayer player, Set<String> ids) {
        if (ids.isEmpty()) return;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && ids.contains(id(stack))) inventory.setItem(slot, ItemStack.EMPTY);
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty() && ids.contains(id(carried))) player.containerMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.sendAllDataToRemote();
        player.containerMenu.sendAllDataToRemote();
    }

    /** Online players whose discoveries are stored under this key. */
    public static List<ServerPlayer> playersUsing(MinecraftServer server, UUID key) {
        if (key.equals(UnlockStore.SHARED)) return List.copyOf(server.getPlayerList().getPlayers());
        ServerPlayer player = server.getPlayerList().getPlayer(key);
        return player == null ? List.of() : List.of(player);
    }

    /** The item's name in the player's language, or its id if it no longer exists. */
    public static Component displayName(String id) {
        net.minecraft.resources.Identifier parsed = net.minecraft.resources.Identifier.tryParse(id);
        if (parsed != null && BuiltInRegistries.ITEM.containsKey(parsed)) {
            return BuiltInRegistries.ITEM.getValue(parsed).getDefaultInstance().getHoverName();
        }
        return Component.literal(id);
    }

    private static Component join(List<Component> parts) {
        var out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            out.append(parts.get(i).copy().withStyle(ChatFormatting.WHITE));
        }
        return out;
    }

    /** Sends a player the full list. */
    public static void sync(ServerPlayer player) {
        Network network = Network.Holder.instance;
        if (!network.canReceive(player)) return;
        List<String> ids = enabled() ? new ArrayList<>(UnlockStore.view(key(player))) : List.of();
        network.send(player, new DiscoveriesPayload(enabled(), true, ids));
    }

    /** Sends the full list to everyone whose list just changed. */
    public static void syncEveryoneSharing(ServerPlayer player) {
        if (UnlockStore.config().sharedDiscoveries) {
            syncAll(server(player));
        } else {
            sync(player);
        }
    }

    public static void syncAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sync(player);
    }

    private static void sendToEveryoneSharing(ServerPlayer player, DiscoveriesPayload payload) {
        Network network = Network.Holder.instance;
        if (UnlockStore.config().sharedDiscoveries) {
            for (ServerPlayer other : server(player).getPlayerList().getPlayers()) {
                if (network.canReceive(other)) network.send(other, payload);
            }
        } else if (network.canReceive(player)) {
            network.send(player, payload);
        }
    }

    private static MinecraftServer server(ServerPlayer player) {
        return player.level().getServer();
    }
}
