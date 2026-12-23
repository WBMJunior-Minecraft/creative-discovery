package net.wbmjunior.creativediscovery.neoforge;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.wbmjunior.creativediscovery.CreativeDiscovery;
import net.wbmjunior.creativediscovery.client.ClientDiscoveries;
import net.wbmjunior.creativediscovery.client.ClientTest;

/** NeoForge client-only setup: forget the last server's discoveries when leaving it. */
@Mod(value = CreativeDiscovery.MOD_ID, dist = Dist.CLIENT)
public final class CreativeDiscoveryNeoForgeClient {
    public CreativeDiscoveryNeoForgeClient(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ClientTest.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> ClientDiscoveries.clear());
    }
}
