package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// Money and shops (D120, D121), part of the synced server config. What the shops sell is set in the game or in their files
// (shop.Shops).
public final class ShopConfig {
    private static ModConfigSpec.ConfigValue<String> moneyFormat;
    private static ModConfigSpec.LongValue startingMoney;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Money, which every player has on an account, and the shops that take it. Operators make shops with /ff shop.").push("shop");
        moneyFormat = builder
                .comment("How amounts of money are written: %s is the number. For example \"%s Credits\" or \"$%s\".")
                .define("moneyFormat", "%s Credits", value -> value instanceof String format && format.length() <= 32 && format.split("%s", -1).length == 2);
        startingMoney = builder
                .comment("What every player has at the beginning.")
                .defineInRange("startingMoney", 0L, 0L, 1_000_000_000L);
        builder.pop();
    }

    public static String moneyFormat() {
        return get(moneyFormat);
    }

    public static long startingMoney() {
        return get(startingMoney);
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private ShopConfig() {
    }
}
