package com.cornspies.fusionfactions.shop;

import java.util.Locale;

import com.cornspies.fusionfactions.config.ShopConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

// Amounts of money as players read them (D120). What the money is called is up to the server's config.
public final class Money {
    // "1,250 Credits"
    public static Component text(long amount) {
        return Component.literal(ShopConfig.moneyFormat().replace("%s", number(amount))).withStyle(ChatFormatting.GOLD);
    }

    public static String number(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    private Money() {
    }
}
