package com.cornspies.fusionfactions.shop;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

// Something that a shop deals in (D121): so many of an item, what players pay for them and what they get for them. A price of 0
// means that the shop doesn't sell it, or doesn't buy it.
public record ShopOffer(ItemStackTemplate item, long buy, long sell) {
    public static final long MAX_PRICE = 1_000_000_000L;

    public static final Codec<ShopOffer> CODEC = RecordCodecBuilder.<ShopOffer>create(instance -> instance.group(
            ItemStackTemplate.CODEC.fieldOf("item").forGetter(ShopOffer::item),
            Codec.LONG.optionalFieldOf("buy", 0L).forGetter(ShopOffer::buy),
            Codec.LONG.optionalFieldOf("sell", 0L).forGetter(ShopOffer::sell))
            .apply(instance, ShopOffer::new)).validate(offer -> {
                Component problem = offer.problem();
                return problem == null ? DataResult.success(offer) : DataResult.error(problem::getString);
            });

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopOffer> STREAM_CODEC = StreamCodec.composite(
            ItemStackTemplate.STREAM_CODEC, ShopOffer::item,
            ByteBufCodecs.VAR_LONG, ShopOffer::buy,
            ByteBufCodecs.VAR_LONG, ShopOffer::sell,
            ShopOffer::new);

    // Why a shop can't deal like this. Null: it can.
    public @Nullable Component problem() {
        if (this.buy < 0L || this.sell < 0L || this.buy > MAX_PRICE || this.sell > MAX_PRICE) {
            return Component.translatable("fusionfactions.shop.offer.error.range", Money.number(MAX_PRICE));
        }
        if (this.buy == 0L && this.sell == 0L) {
            return Component.translatable("fusionfactions.shop.offer.error.no_price");
        }
        if (this.buy > 0L && this.sell > this.buy) {
            return Component.translatable("fusionfactions.shop.offer.error.loss");
        }
        if (ItemStack.validateStrict(new ItemStack(this.item.item(), this.item.count(), this.item.components())).isError()) {
            return Component.translatable("fusionfactions.shop.offer.error.item");
        }
        return null;
    }

    // The same item, whatever the number.
    boolean isFor(ItemStackTemplate item) {
        return this.item.item().equals(item.item()) && this.item.components().equals(item.components());
    }
}
