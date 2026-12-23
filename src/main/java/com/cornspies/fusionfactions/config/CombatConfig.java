package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// What Mekanism's teleporters can't be used for (D100, compat.mekanism.TeleportLock), part of the synced server config.
public final class CombatConfig {
    private static ModConfigSpec.IntValue teleportLockSeconds;
    private static ModConfigSpec.IntValue crateTeleportRadius;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Fights and Mekanism's teleporters: the block, the portable one and the Meka-Tool's Teleportation Unit.",
                "Ender pearls and commands aren't affected.").push("combat");
        teleportLockSeconds = builder
                .comment("How long players can't teleport after they hurt another player or were hurt by one. 0 turns it off.")
                .defineInRange("teleportLockSeconds", 15, 0, 300);
        crateTeleportRadius = builder
                .comment("Nobody can teleport from or to within this many blocks (horizontal) of a supply drop, from its announcement until",
                        "the crate is gone. 0 turns it off.")
                .defineInRange("crateTeleportRadius", 64, 0, 1000);
        builder.pop();
    }

    // 0: off.
    public static int teleportLockTicks() {
        return get(teleportLockSeconds) * 20;
    }

    // 0: off.
    public static int crateTeleportRadius() {
        return get(crateTeleportRadius);
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private CombatConfig() {
    }
}
