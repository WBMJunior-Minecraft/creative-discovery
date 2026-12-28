package net.wbmjunior.creativediscovery.mixin;

import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.wbmjunior.creativediscovery.Discovery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The creative screen asks the server to place any item it likes. This is where the server says no
 * to items the player hasn't discovered. It works the same whether or not the player has the mod.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleSetCreativeModeSlot", at = @At("HEAD"), cancellable = true)
    private void creativediscovery$checkDiscovered(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        // The packet first arrives on the network thread and the game hands it to the server thread.
        // Only judge it there, where the player's inventory is safe to read.
        if (!player.level().getServer().isSameThread()) return;
        if (!Discovery.allowCreativeItem(player, packet.slotNum(), packet.itemStack())) {
            ci.cancel();
            Discovery.refuse(player, packet.itemStack());
        }
    }
}
