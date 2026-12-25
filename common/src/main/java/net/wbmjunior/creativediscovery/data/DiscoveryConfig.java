package net.wbmjunior.creativediscovery.data;

import net.wbmjunior.creativediscovery.util.ItemIds;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings for one world, kept in world/creativediscovery/config.json so each challenge world
 * can have its own rules. Edit the file and run /discovery reload, or restart the server.
 */
public final class DiscoveryConfig {
    /** When false, the creative inventory works as in vanilla. */
    public boolean enabled = true;

    /** Shows "Discovered: Oak Log (12 of 1,500)" above the hotbar when a creative player finds something new. */
    public boolean announceDiscoveries = true;

    /** Every player on the server shares one set of discoveries, for co-op runs. */
    public boolean sharedDiscoveries = false;

    /**
     * Creative players take damage, get hungry and are attacked by mobs, as in survival, so they can
     * die. They keep flight and the creative inventory.
     */
    public boolean creativeTakesDamage = true;

    /**
     * Dying forgets every item the player was carrying, and those items are lost instead of dropped.
     * With shared discoveries this takes the same items off everyone.
     */
    public boolean forgetCarriedOnDeath = true;

    /** How many random discoveries a player forgets each time they die. 0 turns this off. */
    public int forgetOnDeath = 0;

    /** Item ids everyone starts with, for example "minecraft:dirt". */
    public List<String> startingItems = new ArrayList<>();

    public DiscoveryConfig sanitized() {
        if (forgetOnDeath < 0) forgetOnDeath = 0;
        startingItems = ItemIds.clean(startingItems, "startingItems in config.json");
        return this;
    }
}
