package com.cornspies.fusionfactions.shop;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Client to server: a change to the open shop. The server checks whether the player may make one (Economy).
// offer: which one it is about, or where a new one goes. For new ones, slot is the menu's slot with the item to deal in; -1: it's
// this item, from a recipe viewer. count, buy and sell are what the offer says from now on.
public record ShopEditPayload(int containerId, int revision, Action action, int offer, int slot, ItemStack item, int count, long buy, long sell)
        implements CustomPacketPayload {
    public enum Action {
        ADD,
        CHANGE,
        REMOVE,
        UP,
        DOWN
    }

    public static final CustomPacketPayload.Type<ShopEditPayload> TYPE = new CustomPacketPayload.Type<>(FusionFactions.id("shop_edit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ShopEditPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, ShopEditPayload::containerId,
            ByteBufCodecs.VAR_INT, ShopEditPayload::revision,
            NeoForgeStreamCodecs.enumCodec(Action.class), ShopEditPayload::action,
            ByteBufCodecs.VAR_INT, ShopEditPayload::offer,
            ByteBufCodecs.VAR_INT, ShopEditPayload::slot,
            // Checked like the items that players in creative mode make.
            ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC), ShopEditPayload::item,
            ByteBufCodecs.VAR_INT, ShopEditPayload::count,
            ByteBufCodecs.VAR_LONG, ShopEditPayload::buy,
            ByteBufCodecs.VAR_LONG, ShopEditPayload::sell,
            ShopEditPayload::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        // Handlers run on the main server thread by default.
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, ShopEditPayload::handle);
    }

    private static void handle(ShopEditPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && ShopMenu.open(player, payload.containerId) instanceof ShopMenu menu) {
            menu.edit(player, payload);
        }
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
