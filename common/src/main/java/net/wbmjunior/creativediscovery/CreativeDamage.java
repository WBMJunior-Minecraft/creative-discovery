package net.wbmjunior.creativediscovery;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.wbmjunior.creativediscovery.data.UnlockStore;

/**
 * The "creative players take damage" rule. The game keeps creative players safe with one ability
 * flag, invulnerable: it blocks damage, hunger and most mobs. The server clears that flag for
 * creative players while the rule is on, and the game sends it to the player's client, so both
 * sides read the same flag. Flight and instant building stay.
 *
 * A few game checks look at the game mode instead of the flag. The mixins cover the ones that
 * matter for staying alive: fall damage, the health bar, and mobs that ignore a creative target.
 * (26.x needs two more mixins: from 26.1 on, mobs also drop a creative target and neutral mobs calm
 * down at once. 1.21.1 has neither check.)
 */
public final class CreativeDamage {
    private CreativeDamage() {}

    public static boolean ruleOn() {
        return Discovery.enabled() && UnlockStore.config().creativeTakesDamage;
    }

    /** A creative player that can be hurt. Works on both the server and the client. */
    public static boolean isHurtableCreative(Entity entity) {
        return entity instanceof Player player
                && player.isCreative()
                && !player.isSpectator()
                && !player.getAbilities().invulnerable;
    }

    /**
     * For game checks that ask "is this player creative?" to leave them alone: answers as vanilla
     * did, except that a creative player who can be hurt is fair game.
     */
    public static boolean notHurtableCreative(Player player, boolean isCreative) {
        return isCreative && !isHurtableCreative(player);
    }

    /** Runs every tick for every player. Only touches creative players. */
    public static void update(ServerPlayer player) {
        if (!player.isCreative()) return;
        Abilities abilities = player.getAbilities();
        boolean invulnerable = !ruleOn();
        if (abilities.invulnerable != invulnerable) {
            abilities.invulnerable = invulnerable;
            player.onUpdateAbilities();
        }
    }
}
