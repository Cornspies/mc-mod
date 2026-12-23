package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// Teams that players make themselves, and their homes (D93, D106, DESIGN.md §6c), part of the synced server config.
public final class TeamConfig {
    private static ModConfigSpec.BooleanValue enabled;
    private static ModConfigSpec.IntValue maxMembers;
    private static ModConfigSpec.IntValue maxHomes;
    private static ModConfigSpec.IntValue homeWarmupSeconds;
    private static ModConfigSpec.IntValue homeCooldownSeconds;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Teams that players make themselves with /ff team. They are vanilla teams, so /team works on them too.").push("teams");
        enabled = builder
                .comment("Whether players can make, join and leave teams. Turn it off if operators, or another mod, manage the teams.")
                .define("playerTeams", true);
        maxMembers = builder
                .comment("How many members a team can have. 0 means any number. Operators can still add more with /team.")
                .defineInRange("maxMembers", 0, 0, 1000);
        maxHomes = builder
                .comment("How many homes a team can have. Its leader sets them with /ff team sethome, its members go there with /ff team home. If a",
                        "team can have more than one, they get names: /ff team sethome <name>. 0 turns homes off.")
                .defineInRange("maxHomes", 1, 0, 100);
        homeWarmupSeconds = builder
                .comment("How long players have to stand still before they go home. Being hurt interrupts it, too.")
                .defineInRange("homeWarmupSeconds", 5, 0, 300);
        homeCooldownSeconds = builder
                .comment("How long players have to wait after going home until they can do it again.")
                .defineInRange("homeCooldownSeconds", 60, 0, 86_400);
        builder.pop();
    }

    public static boolean enabled() {
        return get(enabled);
    }

    // 0: no limit.
    public static int maxMembers() {
        return get(maxMembers);
    }

    // 0: off.
    public static int maxHomes() {
        return get(maxHomes);
    }

    public static int homeWarmupTicks() {
        return get(homeWarmupSeconds) * 20;
    }

    public static int homeCooldownTicks() {
        return get(homeCooldownSeconds) * 20;
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private TeamConfig() {
    }
}
