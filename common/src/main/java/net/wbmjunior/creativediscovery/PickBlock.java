package net.wbmjunior.creativediscovery;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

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

    /**
     * If the player is looking at a block or mob that gives this item when picked: the ids of everything that
     * block or mob really brings along, itself included (a pot's sherds, what's in an item frame). Otherwise null.
     */
    public static @Nullable Set<String> lookedAt(ServerPlayer player, ItemStack stack) {
        return look(player, (hit, picked) -> picked.is(stack.getItem()) ? real(player, hit, picked) : null);
    }

    /**
     * The game fills an item's block data in from the world when the data names a block's place, which is how
     * Ctrl + pick-block copies a chest with everything in it. A modified game could name any chest in a loaded
     * chunk, so the block has to be one the player is looking at.
     */
    public static boolean mayCopy(ServerPlayer player, ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY);
        if (!data.contains("x") || !data.contains("y") || !data.contains("z")) return true;
        BlockPos pos = BlockEntity.getPosFromTag(data.copyTag());
        if (!player.level().isLoaded(pos) || player.level().getBlockEntity(pos) == null) return true;
        return look(player, (hit, picked) -> hit instanceof BlockHitResult block && block.getBlockPos().equals(pos) ? Set.of() : null) != null;
    }

    private static Set<String> real(ServerPlayer player, HitResult hit, ItemStack picked) {
        Set<String> ids = new HashSet<>();
        Contents.firstUnknown(picked, id -> {
            ids.add(id);
            return true;
        }, player.registryAccess());
        BlockEntity entity = hit instanceof BlockHitResult block ? player.level().getBlockEntity(block.getBlockPos()) : null;
        if (entity != null) Contents.collect(entity.saveCustomOnly(player.registryAccess()), ids);
        return ids;
    }

    private interface Judge {
        /** What to answer for something the player looks at, or null to keep looking. */
        @Nullable Set<String> judge(HitResult hit, ItemStack picked);
    }

    private static @Nullable Set<String> look(ServerPlayer player, Judge judge) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 side = look.cross(Math.abs(look.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(look);
        for (double degrees : RINGS) {
            double off = Math.tan(Math.toRadians(degrees));
            for (int i = 0; i < (degrees == 0 ? 1 : RAYS_PER_RING); i++) {
                double around = Math.PI * 2 * i / RAYS_PER_RING;
                Vec3 ray = look.add(side.scale(Math.cos(around) * off)).add(up.scale(Math.sin(around) * off)).normalize();
                Set<String> answer = along(player, eye, ray, judge);
                if (answer != null) return answer;
            }
        }
        return null;
    }

    /** One look along {@code ray}, stopping at the first block or mob, as the player's own game does. */
    private static @Nullable Set<String> along(ServerPlayer player, Vec3 eye, Vec3 ray, Judge judge) {
        double blockReach = player.blockInteractionRange() + SLACK;
        double entityReach = player.entityInteractionRange() + SLACK;
        BlockHitResult block = player.level().clip(new ClipContext(eye, eye.add(ray.scale(blockReach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        boolean hitBlock = block.getType() == HitResult.Type.BLOCK;
        double limit = hitBlock ? Math.min(entityReach, block.getLocation().distanceTo(eye)) : entityReach;
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, eye.add(ray.scale(limit)),
                player.getBoundingBox().expandTowards(ray.scale(limit)).inflate(1.0),
                other -> !other.isSpectator() && other.isPickable(), limit * limit);
        if (entity != null) return judge(judge, entity, results.entity(player, entity));
        if (!hitBlock) return null;
        return judge(judge, block, results.block(player, player.level().getBlockState(block.getBlockPos()), block));
    }

    private static @Nullable Set<String> judge(Judge judge, HitResult hit, @Nullable ItemStack picked) {
        return picked == null || picked.isEmpty() ? null : judge.judge(hit, picked);
    }
}
