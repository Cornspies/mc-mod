package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// The server's warps (D119), part of the synced server config. Moderators set them in the game.
public final class WarpConfig {
    private static ModConfigSpec.IntValue warmupSeconds;
    private static ModConfigSpec.IntValue cooldownSeconds;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Places that every player can go to with /ff warp. Moderators set them with /ff setwarp <name>.").push("warps");
        warmupSeconds = builder
                .comment("How long players have to stand still before they go to a warp. Being hurt interrupts it, too.")
                .defineInRange("warpWarmupSeconds", 5, 0, 300);
        cooldownSeconds = builder
                .comment("How long players have to wait after going to a warp until they can go to the next one.")
                .defineInRange("warpCooldownSeconds", 10, 0, 86_400);
        builder.pop();
    }

    public static int warmupTicks() {
        return get(warmupSeconds) * 20;
    }

    public static int cooldownTicks() {
        return get(cooldownSeconds) * 20;
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private WarpConfig() {
    }
}
