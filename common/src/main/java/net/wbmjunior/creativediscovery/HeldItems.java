package net.wbmjunior.creativediscovery;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Items a player took out of a slot in the creative screen. That screen moves an item by emptying one slot and
 * asking for the item in another, with nothing on the server holding it in between. A found shulker box can
 * carry items the player hasn't discovered, and a crossbow can hold an arrow the game gave it for free;
 * refusing those on the way to their new slot would delete them.
 */
final class HeldItems {
    private HeldItems() {}

    /** More than every slot a player has, so emptying the whole inventory still remembers it all. */
    private static final int REMEMBERED = 64;
    /** By player, and dropped with them: a player who dies or leaves comes back as a new one. */
    private static final Map<ServerPlayer, Deque<ItemStack>> TAKEN = new WeakHashMap<>();

    /** The creative screen is about to replace what is in a slot (numbered as in the player's own inventory screen). */
    static void leaving(ServerPlayer player, int slot) {
        if (slot < 1 || slot >= player.inventoryMenu.slots.size()) return;
        ItemStack stack = player.inventoryMenu.getSlot(slot).getItem();
        // Anything they know can be asked for again anyway.
        if (stack.isEmpty() || Discovery.undiscovered(player, stack) == null || taken(player, stack)) return;
        Deque<ItemStack> taken = TAKEN.computeIfAbsent(player, p -> new ArrayDeque<>());
        if (taken.size() >= REMEMBERED) taken.removeFirst();
        taken.addLast(stack.copy());
    }

    /** True if the player has exactly this item, or just took it out of a slot. */
    static boolean holds(ServerPlayer player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (ItemStack.isSameItemSameComponents(inventory.getItem(slot), stack)) return true;
        }
        return taken(player, stack);
    }

    private static boolean taken(ServerPlayer player, ItemStack stack) {
        for (ItemStack held : TAKEN.getOrDefault(player, new ArrayDeque<>())) {
            if (ItemStack.isSameItemSameComponents(held, stack)) return true;
        }
        return false;
    }

    /** Forgetting an item takes away the copies in the player's hands, so these go too. */
    static void clear(ServerPlayer player) {
        TAKEN.remove(player);
    }
}
