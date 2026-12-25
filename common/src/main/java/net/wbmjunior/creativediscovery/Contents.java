package net.wbmjunior.creativediscovery;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What an item brings along. A bundle or shulker box shows it; an item's other data can hide it: block data
 * that fills a chest when it is placed, entity data that puts an item in a frame or turns a spawn egg into
 * another mob's, food that leaves something behind. A saved hotbar or a modified game can put any of that on
 * an item the player knows, so the creative screen's items are searched for all of it.
 */
public final class Contents {
    private Contents() {}

    /** Items inside items (a bundle in a shulker box in a bundle) deeper than this are refused. */
    static final int MAX_DEPTH = 8;
    /** The same for data inside data. */
    private static final int MAX_DATA_DEPTH = 64;
    /** The most a container item can hold (ItemContainerContents). */
    private static final int MAX_SLOTS = 256;

    /** Data whose items are looked at one by one instead of by searching the saved form. */
    private static final Set<DataComponentType<?>> READ_DIRECTLY = Set.of(DataComponents.CONTAINER, DataComponents.BUNDLE_CONTENTS,
            DataComponents.CHARGED_PROJECTILES);

    /**
     * The first item in the stack that isn't {@code known}, or null if they all are. Hidden things that aren't
     * an item (dungeon loot, a mob without a spawn egg) come back as the stack that carries them.
     */
    public static @Nullable ItemStack firstUnknown(ItemStack stack, Predicate<String> known, HolderLookup.Provider registries) {
        return firstUnknown(stack, known, registries, 0);
    }

    private static @Nullable ItemStack firstUnknown(ItemStack stack, Predicate<String> known, HolderLookup.Provider registries, int depth) {
        if (stack.isEmpty()) return null;
        if (!known.test(Discovery.id(stack))) return stack;
        List<ItemStack> inside = inside(stack);
        if (!inside.isEmpty() && depth >= MAX_DEPTH) return stack;
        for (ItemStack inner : inside) {
            ItemStack missing = firstUnknown(inner, known, registries, depth + 1);
            if (missing != null) return missing;
        }
        return hidden(stack, known, registries);
    }

    /** What an item visibly carries: a container's, a bundle's or a loaded crossbow's items. */
    static List<ItemStack> inside(ItemStack stack) {
        List<ItemStack> out = new ArrayList<>();
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            for (ItemStackTemplate inner : container.nonEmptyItems()) out.add(inner.create());
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            for (ItemStackTemplate inner : bundle.items()) out.add(inner.create());
        }
        ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null) {
            for (ItemStackTemplate inner : charged.items()) out.add(inner.create());
        }
        return out;
    }

    /** Takes some items out of what a stack carries, at any depth. Returns the stack itself when it carried none of them. */
    static ItemStack without(ItemStack stack, Set<String> ids) {
        return without(stack, ids, 0);
    }

    private static ItemStack without(ItemStack stack, Set<String> ids, int depth) {
        if (depth >= MAX_DEPTH || !carriesAny(stack, ids, 0)) return stack;
        ItemStack out = stack.copy();
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            // Empty places stay, so everything else keeps its slot.
            NonNullList<ItemStack> left = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
            container.copyInto(left);
            left.replaceAll(inner -> ids.contains(Discovery.id(inner)) ? ItemStack.EMPTY : without(inner, ids, depth + 1));
            out.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(left));
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) out.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(leftOf(bundle.items(), ids, depth)));
        ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null) out.set(DataComponents.CHARGED_PROJECTILES, new ChargedProjectiles(leftOf(charged.items(), ids, depth)));
        return out;
    }

    private static List<ItemStackTemplate> leftOf(Iterable<ItemStackTemplate> items, Set<String> ids, int depth) {
        List<ItemStackTemplate> left = new ArrayList<>();
        for (ItemStackTemplate template : items) {
            ItemStack inner = template.create();
            if (!ids.contains(Discovery.id(inner))) left.add(ItemStackTemplate.fromNonEmptyStack(without(inner, ids, depth + 1)));
        }
        return left;
    }

    private static boolean carriesAny(ItemStack stack, Set<String> ids, int depth) {
        for (ItemStack inner : inside(stack)) {
            if (ids.contains(Discovery.id(inner)) || depth < MAX_DEPTH && carriesAny(inner, ids, depth + 1)) return true;
        }
        return false;
    }

    // ---- hidden in an item's data ----

    /** Only data that was changed from what the item normally has is searched: a stew always leaves its bowl behind. */
    private static @Nullable ItemStack hidden(ItemStack stack, Predicate<String> known, HolderLookup.Provider registries) {
        if (stack.getItem() instanceof SpawnEggItem) {
            EntityType<?> mob = mobOf(stack);
            if (mob != null && mob != mobOf(new ItemStack(stack.getItem()))) {
                String other = eggOf(mob);
                if (other == null) return stack;
                if (!known.test(other)) return named(other, stack);
            }
        }
        Search search = new Search(known);
        for (TypedDataComponent<?> component : stack.getComponentsPatch().split().added()) {
            DataComponentType<?> type = component.type();
            if (READ_DIRECTLY.contains(type)) continue;
            if (type == DataComponents.CONTAINER_LOOT) return stack;
            Tag saved = save(type, component.value(), registries);
            if (saved == null) continue;
            if (type == DataComponents.BLOCK_ENTITY_DATA || type == DataComponents.ENTITY_DATA || type == DataComponents.BUCKET_ENTITY_DATA) {
                search.data(saved, true, 0);
            } else if (type == DataComponents.POT_DECORATIONS) {
                search.pot(saved);
            } else {
                search.stacks(saved, 0);
            }
            if (search.found) return search.id == null ? stack : named(search.id, stack);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Tag save(DataComponentType<?> type, Object value, HolderLookup.Provider registries) {
        var codec = ((DataComponentType<Object>) type).codec();
        if (codec == null) return null; // never saved, so it can't come from a saved hotbar
        try {
            return codec.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), value).result().orElse(null);
        } catch (RuntimeException e) {
            return null; // another mod's data that can't be written down
        }
    }

    private static ItemStack named(String id, ItemStack otherwise) {
        Identifier parsed = Identifier.tryParse(id);
        Item item = parsed == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(parsed);
        return item == Items.AIR ? otherwise : new ItemStack(item);
    }

    private static @Nullable EntityType<?> mobOf(ItemStack egg) {
        var data = egg.get(DataComponents.ENTITY_DATA);
        return data == null ? null : data.type();
    }

    private static @Nullable String eggOf(EntityType<?> type) {
        return SpawnEggItem.byId(type).map(egg -> Discovery.id(egg.value())).orElse(null);
    }

    /** Looks through saved data until it finds something that isn't known. */
    private static final class Search {
        private final Predicate<String> known;
        boolean found;
        /** The unknown item, or null when it isn't an item. */
        @Nullable String id;

        Search(Predicate<String> known) {
            this.known = known;
        }

        /** A saved stack has nothing else in it; a single item (what a food leaves behind) is saved without a count. */
        private static final Set<String> STACK_KEYS = Set.of("id", "count", "components", "slot", "Slot");

        private void check(String item) {
            if (!found && !known.test(item)) {
                found = true;
                id = item;
            }
        }

        private void refuse() {
            found = true;
        }

        /** Well-formed data of any kind, other mods' included: only what looks like a saved item stack counts. */
        void stacks(Tag tag, int depth) {
            if (found) return;
            if (depth > MAX_DATA_DEPTH) {
                refuse();
            } else if (tag instanceof CompoundTag compound) {
                String named = string(compound, "id");
                if (named != null && STACK_KEYS.containsAll(compound.keySet())) item(named);
                for (String key : compound.keySet()) stacks(compound.get(key), depth + 1);
            } else if (tag instanceof ListTag list) {
                for (Tag inner : list) stacks(inner, depth + 1);
            }
        }

        /** A decorated pot's sides: 26.4 names each side and can store a whole item there, older versions list four ids. */
        void pot(Tag tag) {
            if (tag instanceof StringTag side) {
                if (!isItem(side.value(), Items.BRICK)) item(side.value());
            } else if (tag instanceof ListTag sides) {
                for (Tag side : sides) pot(side);
            } else if (tag instanceof CompoundTag compound) {
                String named = string(compound, "id");
                if (named == null) {
                    for (String side : compound.keySet()) pot(compound.get(side));
                } else {
                    pot(compound.get("id"));
                    if (compound.contains("components")) stacks(compound.get("components"), 0);
                }
            }
        }

        /** Block and entity data, which can be typed freely: anything that would become an item, block, mob or loot counts. */
        void data(Tag tag, boolean outermost, int depth) {
            if (found) return;
            if (depth > MAX_DATA_DEPTH) {
                refuse();
            } else if (tag instanceof CompoundTag compound) {
                for (String key : compound.keySet()) {
                    Tag value = compound.get(key);
                    if (value instanceof StringTag text) {
                        String named = text.value();
                        // The outermost id is the block or mob the item itself makes.
                        if (key.equals("id")) {
                            if (!outermost) thing(named);
                        } else if (key.equals("Name")) {
                            block(named);
                        } else if (key.toLowerCase(Locale.ROOT).replace("_", "").endsWith("loottable") && !named.isEmpty()) {
                            refuse();
                        }
                    } else if (key.equals("sherds") && value instanceof ListTag sherds) {
                        for (Tag sherd : sherds) if (sherd instanceof StringTag text && !isItem(text.value(), Items.BRICK)) item(text.value());
                    } else {
                        data(value, false, depth + 1);
                    }
                }
            } else if (tag instanceof ListTag list) {
                for (Tag inner : list) data(inner, false, depth + 1);
            }
        }

        /** An id inside data: an item, or a mob that comes along (then its spawn egg must be known). */
        private void thing(String named) {
            if (item(named)) return;
            Identifier parsed = Identifier.tryParse(named);
            if (parsed == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(parsed)) return;
            String egg = eggOf(BuiltInRegistries.ENTITY_TYPE.getValue(parsed));
            if (egg == null) refuse();
            else check(egg);
        }

        private boolean item(String named) {
            Identifier parsed = Identifier.tryParse(named);
            if (parsed == null || !BuiltInRegistries.ITEM.containsKey(parsed)) return false;
            if (BuiltInRegistries.ITEM.getValue(parsed) != Items.AIR) check(parsed.toString());
            return true;
        }

        private void block(String named) {
            Identifier parsed = Identifier.tryParse(named);
            if (parsed == null || !BuiltInRegistries.BLOCK.containsKey(parsed)) return;
            var block = BuiltInRegistries.BLOCK.getValue(parsed);
            if (block.defaultBlockState().isAir()) return;
            Item item = block.asItem();
            if (item == Items.AIR) refuse();
            else check(Discovery.id(item));
        }

        private static boolean isItem(String named, Item item) {
            Identifier parsed = Identifier.tryParse(named);
            return parsed != null && BuiltInRegistries.ITEM.getKey(item).equals(parsed);
        }

        private static @Nullable String string(CompoundTag tag, String key) {
            return tag.get(key) instanceof StringTag text ? text.value() : null;
        }
    }

}
