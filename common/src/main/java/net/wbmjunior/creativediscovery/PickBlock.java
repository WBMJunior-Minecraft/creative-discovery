package net.wbmjunior.creativediscovery;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Pick-block on 1.21.1. On 26.x the player's game says "I picked this block" and the server hands the
 * item over. On 1.21.1 the player's game makes the item itself and sends it with the same packet the
 * creative screen uses, so the server can't tell the two apart by the packet. Instead it looks for
 * itself: an item the player hasn't discovered is allowed when a block or mob in front of their eyes
 * gives exactly that item. That works for players without the mod too.
 */
public final class PickBlock {
    private PickBlock() {}

    /**
     * How a block or mob turns into an item, as the player's game does it. The loaders let mods change
     * this, so each loader module sets its own version when it starts.
     */
    public interface Results {
        @Nullable ItemStack block(ServerPlayer player, BlockState state, BlockHitResult hit);

        @Nullable ItemStack entity(ServerPlayer player, EntityHitResult hit);
    }

    public static Results results = new Results() {
        @Override
        public ItemStack block(ServerPlayer player, BlockState state, BlockHitResult hit) {
            return state.getBlock().getCloneItemStack(player.level(), hit.getBlockPos(), state);
        }

        @Override
        public @Nullable ItemStack entity(ServerPlayer player, EntityHitResult hit) {
            return hit.getEntity().getPickResult();
        }
    };

    /**
     * The server hears about a turn of the head once a tick, and the pick can arrive just before that.
     * So it also looks a little to every side: rings this many degrees around where the player looks.
     */
    private static final double[] RINGS = {0, 3, 7, 12};
    private static final int RAYS_PER_RING = 8;
    /** The same goes for the distance: a moving player can be a step closer than the server knows. */
    private static final double SLACK = 1.0;

    /** True if the player is looking at a block or mob that gives this item when picked. */
    public static boolean looksAt(ServerPlayer player, ItemStack stack) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 side = look.cross(Math.abs(look.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(look);
        for (double degrees : RINGS) {
            double off = Math.tan(Math.toRadians(degrees));
            for (int i = 0; i < (degrees == 0 ? 1 : RAYS_PER_RING); i++) {
                double around = Math.PI * 2 * i / RAYS_PER_RING;
                Vec3 ray = look.add(side.scale(Math.cos(around) * off)).add(up.scale(Math.sin(around) * off)).normalize();
                if (gives(player, eye, ray, stack)) return true;
            }
        }
        return false;
    }

    /** One look along {@code ray}, stopping at the first block or mob, as the player's own game does. */
    private static boolean gives(ServerPlayer player, Vec3 eye, Vec3 ray, ItemStack stack) {
        double blockReach = player.blockInteractionRange() + SLACK;
        double entityReach = player.entityInteractionRange() + SLACK;
        BlockHitResult block = player.level().clip(new ClipContext(eye, eye.add(ray.scale(blockReach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        boolean hitBlock = block.getType() == HitResult.Type.BLOCK;
        double limit = hitBlock ? Math.min(entityReach, block.getLocation().distanceTo(eye)) : entityReach;
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, eye.add(ray.scale(limit)),
                player.getBoundingBox().expandTowards(ray.scale(limit)).inflate(1.0),
                other -> !other.isSpectator() && other.isPickable(), limit * limit);
        if (entity != null) return same(results.entity(player, entity), stack);
        if (!hitBlock) return false;
        BlockPos pos = block.getBlockPos();
        return same(results.block(player, player.level().getBlockState(pos), block), stack);
    }

    private static boolean same(@Nullable ItemStack picked, ItemStack asked) {
        return picked != null && !picked.isEmpty() && picked.is(asked.getItem());
    }
}
