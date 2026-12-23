package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// Teams that players make themselves (D93, DESIGN.md §6c.1), part of the synced server config. Their homes are in HomeConfig.
public final class TeamConfig {
    private static ModConfigSpec.BooleanValue enabled;
    private static ModConfigSpec.IntValue maxMembers;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Teams that players make themselves with /ff team. They are vanilla teams, so /team works on them too.").push("teams");
        enabled = builder
                .comment("Whether players can make, join and leave teams. Turn it off if operators, or another mod, manage the teams.")
                .define("playerTeams", true);
        maxMembers = builder
                .comment("How many members a team can have. 0 means any number. Operators can still add more with /team.")
                .defineInRange("maxMembers", 0, 0, 1000);
        HomeConfig.defineTeams(builder);
        builder.pop();
    }

    public static boolean enabled() {
        return get(enabled);
    }

    // 0: no limit.
    public static int maxMembers() {
        return get(maxMembers);
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private TeamConfig() {
    }
}
