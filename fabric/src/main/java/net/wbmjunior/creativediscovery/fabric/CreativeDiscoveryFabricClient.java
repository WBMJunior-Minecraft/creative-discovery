package net.wbmjunior.creativediscovery.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.wbmjunior.creativediscovery.client.ClientDiscoveries;
import net.wbmjunior.creativediscovery.client.ClientTest;
import net.wbmjunior.creativediscovery.network.DiscoveriesPayload;

/** Fabric client entry point: listens for the server's discovery list. */
public final class CreativeDiscoveryFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(DiscoveriesPayload.TYPE,
                (payload, context) -> ClientDiscoveries.handle(payload));
        ClientTickEvents.END_CLIENT_TICK.register(ClientTest::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientDiscoveries.clear());
    }
}
