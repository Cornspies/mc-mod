package com.cornspies.fusionfactions.shop;

import java.util.List;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Server to client: what the open shop deals in (ShopMenu), and whether the player may change it.
public record ShopContentsPayload(int containerId, int revision, boolean editable, List<ShopOffer> offers) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShopContentsPayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("shop_contents"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ShopContentsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, ShopContentsPayload::containerId,
            ByteBufCodecs.VAR_INT, ShopContentsPayload::revision,
            ByteBufCodecs.BOOL, ShopContentsPayload::editable,
            ShopOffer.STREAM_CODEC.apply(ByteBufCodecs.list(Shop.MAX_OFFERS)), ShopContentsPayload::offers,
            ShopContentsPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (payload, context) -> ShopMenu.receive(context.player(), payload));
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
