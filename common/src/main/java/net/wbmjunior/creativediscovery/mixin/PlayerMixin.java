package net.wbmjunior.creativediscovery.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.wbmjunior.creativediscovery.CreativeDamage;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The game skips fall damage for anyone allowed to fly, which includes every creative player.
 * Vanilla checks that inside causeFallDamage and NeoForge moves the check, so instead of patching
 * the check itself, a creative player who can be hurt is "not allowed to fly" for the length of
 * that one call. Flying still resets the fall, so only a drop after flight is turned off hurts.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
    @WrapMethod(method = "causeFallDamage")
    private boolean creativediscovery$fallDamage(float distance, float multiplier, DamageSource source,
                                                 Operation<Boolean> original) {
        Player self = (Player) (Object) this;
        Abilities abilities = self.getAbilities();
        if (!abilities.mayfly || abilities.flying || !CreativeDamage.isHurtableCreative(self)) {
            return original.call(distance, multiplier, source);
        }
        abilities.mayfly = false;
        try {
            return original.call(distance, multiplier, source);
        } finally {
            abilities.mayfly = true;
        }
    }
}
