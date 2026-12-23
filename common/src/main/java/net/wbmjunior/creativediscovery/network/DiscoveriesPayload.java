package net.wbmjunior.creativediscovery.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.wbmjunior.creativediscovery.CreativeDiscovery;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: which items the player has discovered, so the creative screen can hide the rest.
 *
 * @param enabled whether the rules are on in this world; when false the client shows every item
 * @param replace true for the full list (on join, after a reset), false to add to what the client has
 * @param itemIds item ids such as "minecraft:oak_log"
 */
public record DiscoveriesPayload(boolean enabled, boolean replace, List<String> itemIds) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<DiscoveriesPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CreativeDiscovery.MOD_ID, "discoveries"));

    /** Far above the number of items in a modpack, and small enough to stop a broken packet early. */
    private static final int MAX_IDS = 65536;

    public static final StreamCodec<FriendlyByteBuf, DiscoveriesPayload> STREAM_CODEC =
            StreamCodec.ofMember(DiscoveriesPayload::write, DiscoveriesPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(enabled);
        buf.writeBoolean(replace);
        buf.writeVarInt(itemIds.size());
        for (String id : itemIds) buf.writeUtf(id);
    }

    private static DiscoveriesPayload read(FriendlyByteBuf buf) {
        boolean enabled = buf.readBoolean();
        boolean replace = buf.readBoolean();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_IDS) throw new IllegalArgumentException("Too many item ids: " + size);
        List<String> ids = new ArrayList<>(size);
        for (int i = 0; i < size; i++) ids.add(buf.readUtf());
        return new DiscoveriesPayload(enabled, replace, ids);
    }

    @Override
    public Type<DiscoveriesPayload> type() {
        return TYPE;
    }
}
