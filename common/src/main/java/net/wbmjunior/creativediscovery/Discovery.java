package net.wbmjunior.creativediscovery;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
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
 * (see {@link PickBlock}), crafted, smelted, picked up, or took from a chest.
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

    /** True if the id names an item that exists now. Ids from a removed mod stay saved but don't count. */
    public static boolean exists(String id) {
        net.minecraft.resources.ResourceLocation parsed = net.minecraft.resources.ResourceLocation.tryParse(id);
        return parsed != null && BuiltInRegistries.ITEM.containsKey(parsed);
    }

    /** How many of a list's discoveries are items that exist now. */
    public static int foundCount(UUID key) {
        int count = 0;
        for (String id : UnlockStore.view(key)) {
            if (exists(id)) count++;
        }
        return count;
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
     * Called when a creative player's game asks the server to put an item in their inventory (or drop it,
     * with a slot below 0). Returns false to refuse.
     */
    public static boolean allowCreativeItem(ServerPlayer player, int slot, ItemStack stack) {
        if (!enabled()) return true;
        // Count what they already hold first: moving an item around inside the creative screen
        // also arrives as this packet, and the item must not be refused just because the
        // tick scan hasn't seen it yet.
        scan(player);
        boolean allowed = allowed(player, stack);
        if (allowed) HeldItems.leaving(player, slot);
        return allowed;
    }

    private static boolean allowed(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (!PickBlock.mayCopy(player, stack)) return false;
        if (undiscovered(player, stack) == null) return true;
        // Something they really hold stays theirs when they move it, whatever it carries.
        if (HeldItems.holds(player, stack)) return true;
        // Pick-block sends this same packet on 1.21.1, and picking a block or mob is a way to discover it.
        // Anything it carries that the real one doesn't still has to be known.
        Set<String> picked = PickBlock.lookedAt(player, stack);
        UUID key = key(player);
        return picked != null
                && Contents.firstUnknown(stack, id -> picked.contains(id) || UnlockStore.has(key, id), player.registryAccess()) == null;
    }

    /**
     * The first item in the stack the player hasn't discovered, or null if they know it all.
     * What the item carries is checked too, however it carries it (see {@link Contents}).
     */
    public static ItemStack undiscovered(ServerPlayer player, ItemStack stack) {
        UUID key = key(player);
        return Contents.firstUnknown(stack, id -> UnlockStore.has(key, id), player.registryAccess());
    }

    /** Adds an item and everything inside it (a bundle's or shulker box's items) to a set of ids. */
    private static void addWithContents(Set<String> ids, ItemStack stack, int depth) {
        if (stack.isEmpty()) return;
        ids.add(id(stack));
        if (depth >= Contents.MAX_DEPTH) return;
        for (ItemStack inner : Contents.inside(stack)) addWithContents(ids, inner, depth + 1);
    }

    /** Tells the player once in a while that an item is still undiscovered, without spamming. */
    public static void refuse(ServerPlayer player, ItemStack stack) {
        ItemStack missing = undiscovered(player, stack);
        if (missing == null) missing = stack;
        player.sendSystemMessage(Component.literal("Not discovered yet: ")
                .withStyle(ChatFormatting.RED)
                .append(missing.getHoverName().copy().withStyle(ChatFormatting.WHITE)), true);
        // The player's game already shows the item in the slot; send the real inventory back.
        player.inventoryMenu.sendAllDataToRemote();
        player.containerMenu.sendAllDataToRemote();
    }

    private static void announce(ServerPlayer player, ItemStack stack) {
        if (!UnlockStore.config().announceDiscoveries) return;
        int found = foundCount(key(player));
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
                addWithContents(forgotten, inventory.getItem(slot), 0);
            }
            addWithContents(forgotten, player.containerMenu.getCarried(), 0);
            // The game hands back (or drops) what lies in a crafting grid or an anvil, so it counts as carried.
            for (Slot slot : openSlots(player)) addWithContents(forgotten, slot.getItem(), 0);
        }
        if (config.forgetOnDeath > 0) {
            List<String> rest = new ArrayList<>(UnlockStore.view(key));
            rest.removeAll(forgotten);
            rest.removeAll(keep);
            // Ids from a removed mod aren't worth forgetting: the player can't hold them anyway.
            rest.removeIf(id -> !exists(id));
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
        HeldItems.clear(player);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            ItemStack left = without(stack, ids);
            if (left != stack) inventory.setItem(slot, left);
        }
        ItemStack carried = player.containerMenu.getCarried();
        ItemStack carriedLeft = without(carried, ids);
        if (carriedLeft != carried) player.containerMenu.setCarried(carriedLeft);
        for (Slot slot : openSlots(player)) {
            ItemStack left = without(slot.getItem(), ids);
            if (left != slot.getItem()) slot.set(left);
        }
        player.inventoryMenu.sendAllDataToRemote();
        player.containerMenu.sendAllDataToRemote();
    }

    /** What is left of a stack when these items are taken away: nothing, or a box or bundle without them. */
    private static ItemStack without(ItemStack stack, Set<String> ids) {
        if (stack.isEmpty()) return stack;
        return ids.contains(id(stack)) ? ItemStack.EMPTY : Contents.without(stack, ids);
    }

    /**
     * The 2x2 grid in the inventory, and the open screen's slots whose items the game hands back when the
     * screen closes: a crafting table's grid, or what lies in an anvil, enchanting table and the like.
     */
    private static List<Slot> openSlots(ServerPlayer player) {
        // Slot 0 of both crafting menus is the result; getSize() counts it and the grid after it.
        List<Slot> slots = new ArrayList<>(player.inventoryMenu.slots.subList(1, player.inventoryMenu.getSize()));
        AbstractContainerMenu open = player.containerMenu;
        if (open instanceof CraftingMenu crafting) {
            slots.addAll(crafting.slots.subList(1, crafting.getSize()));
        } else if (open instanceof ItemCombinerMenu || open instanceof EnchantmentMenu || open instanceof GrindstoneMenu
                || open instanceof LoomMenu || open instanceof CartographyTableMenu || open instanceof StonecutterMenu
                || open instanceof BeaconMenu || open instanceof MerchantMenu) {
            for (Slot slot : open.slots) {
                // Results show what would be made; nothing can be put there.
                if (!(slot.container instanceof Inventory) && slot.hasItem() && slot.mayPlace(slot.getItem())) slots.add(slot);
            }
        }
        return slots;
    }

    /** Online players whose discoveries are stored under this key. */
    public static List<ServerPlayer> playersUsing(MinecraftServer server, UUID key) {
        if (key.equals(UnlockStore.SHARED)) return List.copyOf(server.getPlayerList().getPlayers());
        ServerPlayer player = server.getPlayerList().getPlayer(key);
        return player == null ? List.of() : List.of(player);
    }

    /** The item's name in the player's language, or its id if it no longer exists. */
    public static Component displayName(String id) {
        net.minecraft.resources.ResourceLocation parsed = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (parsed != null && BuiltInRegistries.ITEM.containsKey(parsed)) {
            return BuiltInRegistries.ITEM.get(parsed).getDefaultInstance().getHoverName();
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
        for (DiscoveriesPayload payload : fullList(enabled(), ids)) network.send(player, payload);
    }

    /**
     * Fabric API drops the connection for a mod packet over 1 MiB, which a big modpack's full list can
     * pass (about 32,000 ids). So the full list goes out in parts well under that: the first replaces
     * what the player's game has, the rest add to it.
     */
    static final int MAX_PAYLOAD_BYTES = 256 * 1024;

    public static List<DiscoveriesPayload> fullList(boolean enabled, List<String> ids) {
        List<DiscoveriesPayload> out = new ArrayList<>();
        List<String> part = new ArrayList<>();
        int bytes = 16;
        for (String id : ids) {
            int size = 3 + id.length() * 3; // length prefix plus the most UTF-8 can take
            if (!part.isEmpty() && bytes + size > MAX_PAYLOAD_BYTES) {
                out.add(new DiscoveriesPayload(enabled, out.isEmpty(), part));
                part = new ArrayList<>();
                bytes = 16;
            }
            part.add(id);
            bytes += size;
        }
        if (!part.isEmpty() || out.isEmpty()) out.add(new DiscoveriesPayload(enabled, out.isEmpty(), part));
        return out;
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
