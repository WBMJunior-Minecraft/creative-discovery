package net.wbmjunior.creativediscovery.util;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.wbmjunior.creativediscovery.CreativeDiscovery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Item ids from the mod's files, which people edit by hand. */
public final class ItemIds {
    private ItemIds() {}

    /**
     * The ids written the way the game writes them ("Dirt" is minecraft:dirt). A comma after the last id reads
     * as an empty entry; that and anything that can't be an id is left out. Ids of removed mods stay, and an
     * item that an older Minecraft knew under another name gets the name it has now.
     */
    public static List<String> clean(List<String> ids, String where) {
        List<String> out = new ArrayList<>();
        if (ids == null) return out;
        for (String id : ids) {
            if (id == null || id.isBlank()) continue;
            Identifier parsed = Identifier.tryParse(id.trim().toLowerCase(Locale.ROOT));
            if (parsed == null) CreativeDiscovery.LOG.warn("Skipping \"{}\" in {}: it isn't an item id", id, where);
            else out.add(current(parsed));
        }
        return out;
    }

    /** Minecraft 1.21.1, the oldest version the mod is made for. */
    private static final int OLDEST_DATA_VERSION = 3955;

    /** The game renames an item now and then (chain became iron_chain) and updates worlds, but not mods' files. */
    private static String current(Identifier id) {
        if (!id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) || BuiltInRegistries.ITEM.containsKey(id)) return id.toString();
        return DataFixers.getDataFixer().update(References.ITEM_NAME, new Dynamic<>(JsonOps.INSTANCE, new JsonPrimitive(id.toString())),
                OLDEST_DATA_VERSION, SharedConstants.getCurrentVersion().dataVersion().version()).asString(id.toString());
    }
}
