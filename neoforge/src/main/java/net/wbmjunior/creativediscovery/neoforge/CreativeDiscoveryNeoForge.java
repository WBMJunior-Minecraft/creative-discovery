package net.wbmjunior.creativediscovery.neoforge;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.wbmjunior.creativediscovery.CreativeDiscovery;
import net.wbmjunior.creativediscovery.PickBlock;
import net.wbmjunior.creativediscovery.client.ClientDiscoveries;
import net.wbmjunior.creativediscovery.network.DiscoveriesPayload;
import net.wbmjunior.creativediscovery.network.Network;

/** NeoForge entry point. It only forwards loader events to the shared code. */
@Mod(CreativeDiscovery.MOD_ID)
public final class CreativeDiscoveryNeoForge {
    public CreativeDiscoveryNeoForge(IEventBus modBus) {
        // optional(): players without the mod can still join, and the server still enforces the rules for them.
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .optional()
                .playToClient(DiscoveriesPayload.TYPE, DiscoveriesPayload.STREAM_CODEC,
                        (payload, context) -> ClientDiscoveries.handle(payload)));
        Network.Holder.instance = new Network() {
            @Override
            public boolean canReceive(ServerPlayer player) {
                return player.connection != null && player.connection.hasChannel(DiscoveriesPayload.TYPE);
            }

            @Override
            public void send(ServerPlayer player, DiscoveriesPayload payload) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        };

        PickBlock.results = new PickBlock.Results() {
            @Override
            public ItemStack block(ServerPlayer player, BlockState state, BlockHitResult hit) {
                return state.getCloneItemStack(hit, player.level(), hit.getBlockPos(), player);
            }

            @Override
            public ItemStack entity(ServerPlayer player, EntityHitResult hit) {
                return hit.getEntity().getPickedResult(hit);
            }
        };

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                CreativeDiscovery.registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
                CreativeDiscovery.onServerStarted(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) ->
                CreativeDiscovery.onServerStopped(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) ->
                CreativeDiscovery.onServerTick(event.getServer()));
        // Lowest priority, and skipped if another mod cancels the death: this fires before the
        // player's items drop, so forgotten items can be taken away before they hit the ground.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) CreativeDiscovery.onPlayerDeath(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) CreativeDiscovery.onPlayerJoin(player);
        });
    }
}
