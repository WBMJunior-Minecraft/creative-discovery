package net.wbmjunior.creativediscovery.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.block.BlockPickInteractionAware;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.EntityPickInteractionAware;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.wbmjunior.creativediscovery.CreativeDiscovery;
import net.wbmjunior.creativediscovery.PickBlock;
import net.wbmjunior.creativediscovery.network.DiscoveriesPayload;
import net.wbmjunior.creativediscovery.network.Network;

/** Fabric entry point. It only forwards loader events to the shared code. */
public final class CreativeDiscoveryFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(DiscoveriesPayload.TYPE, DiscoveriesPayload.STREAM_CODEC);
        Network.Holder.instance = new Network() {
            @Override
            public boolean canReceive(ServerPlayer player) {
                return ServerPlayNetworking.canSend(player, DiscoveriesPayload.TYPE);
            }

            @Override
            public void send(ServerPlayer player, DiscoveriesPayload payload) {
                ServerPlayNetworking.send(player, payload);
            }
        };

        PickBlock.Results vanilla = PickBlock.results;
        PickBlock.results = new PickBlock.Results() {
            @Override
            public ItemStack block(ServerPlayer player, BlockState state, BlockHitResult hit) {
                return state.getBlock() instanceof BlockPickInteractionAware aware
                        ? aware.getPickedStack(state, player.level(), hit.getBlockPos(), player, hit) : vanilla.block(player, state, hit);
            }

            @Override
            public ItemStack entity(ServerPlayer player, EntityHitResult hit) {
                return hit.getEntity() instanceof EntityPickInteractionAware aware
                        ? aware.getPickedStack(player, hit) : vanilla.entity(player, hit);
            }
        };

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                CreativeDiscovery.registerCommands(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(CreativeDiscovery::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(CreativeDiscovery::onServerStopped);
        ServerTickEvents.END_SERVER_TICK.register(CreativeDiscovery::onServerTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                CreativeDiscovery.onPlayerJoin(handler.player));
    }
}
