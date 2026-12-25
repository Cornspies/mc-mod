package com.cornspies.fusionfactions.shop;

import com.cornspies.fusionfactions.FusionFactions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client to server: a player would like to buy or sell one of the open shop's offers, so many times. Intent only (§3.2.1): the
// server knows the prices, the money and the items (Trading).
public record ShopTradePayload(int containerId, int revision, int offer, boolean buy, int times) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShopTradePayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("shop_trade"));
    private static final StreamCodec<ByteBuf, ShopTradePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, ShopTradePayload::containerId,
            ByteBufCodecs.VAR_INT, ShopTradePayload::revision,
            ByteBufCodecs.VAR_INT, ShopTradePayload::offer,
            ByteBufCodecs.BOOL, ShopTradePayload::buy,
            ByteBufCodecs.VAR_INT, ShopTradePayload::times,
            ShopTradePayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        // Handlers run on the main server thread by default.
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, ShopTradePayload::handle);
    }

    private static void handle(ShopTradePayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && ShopMenu.open(player, payload.containerId) instanceof ShopMenu menu) {
            menu.trade(player, payload);
        }
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
