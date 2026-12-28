package net.wbmjunior.creativediscovery.util;

import net.minecraft.resources.ResourceLocation;
import net.wbmjunior.creativediscovery.CreativeDiscovery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Item ids from the mod's files, which people edit by hand. */
public final class ItemIds {
    private ItemIds() {}

    /**
     * The ids written the way the game writes them ("Dirt" is minecraft:dirt). A comma after the last id reads
     * as an empty entry; that and anything that can't be an id is left out. Ids of removed mods stay.
     */
    public static List<String> clean(List<String> ids, String where) {
        List<String> out = new ArrayList<>();
        if (ids == null) return out;
        for (String id : ids) {
            if (id == null || id.isBlank()) continue;
            ResourceLocation parsed = ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
            if (parsed == null) CreativeDiscovery.LOG.warn("Skipping \"{}\" in {}: it isn't an item id", id, where);
            else out.add(parsed.toString());
        }
        return out;
    }
}
