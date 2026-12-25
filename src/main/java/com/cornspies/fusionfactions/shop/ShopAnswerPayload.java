package com.cornspies.fusionfactions.shop;

import java.util.Optional;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Server to client: how much money the player has, for the open shop (ShopMenu), and what came of a trade or a change, if it is about
// one.
public record ShopAnswerPayload(int containerId, long money, boolean done, Optional<Component> message) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShopAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("shop_answer"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ShopAnswerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, ShopAnswerPayload::containerId,
            ByteBufCodecs.VAR_LONG, ShopAnswerPayload::money,
            ByteBufCodecs.BOOL, ShopAnswerPayload::done,
            ComponentSerialization.OPTIONAL_STREAM_CODEC, ShopAnswerPayload::message,
            ShopAnswerPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (payload, context) -> ShopMenu.receive(context.player(), payload));
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
