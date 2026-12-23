package com.cornspies.fusionfactions.config;

import net.neoforged.neoforge.common.ModConfigSpec;

// How many homes there can be and how long it takes to go there, part of the synced server config: for teams in [teams] (D106), for
// every single player in [playerHomes] (D107). Both have the same options.
public final class HomeConfig {
    private static HomeConfig ofTeams;
    private static HomeConfig ofPlayers;

    private final ModConfigSpec.IntValue maxHomes;
    private final ModConfigSpec.IntValue warmupSeconds;
    private final ModConfigSpec.IntValue cooldownSeconds;

    // Into the section that is open in the builder.
    private HomeConfig(ModConfigSpec.Builder builder, String translation, String home, String... comment) {
        this.maxHomes = builder
                .comment(comment)
                .translation(translation)
                .defineInRange("maxHomes", 1, 0, 100);
        this.warmupSeconds = builder
                .comment("How long players have to stand still before they go to " + home + ". Being hurt interrupts it, too.")
                .defineInRange("homeWarmupSeconds", 5, 0, 300);
        this.cooldownSeconds = builder
                .comment("How long players have to wait after going to " + home + " until they can do it again.")
                .defineInRange("homeCooldownSeconds", 60, 0, 86_400);
    }

    static void defineTeams(ModConfigSpec.Builder builder) {
        ofTeams = new HomeConfig(builder, "fusionfactions.configuration.teams.maxHomes", "their team's home",
                "How many homes a team can have. Its leader sets them with /ff team sethome, its members go there with /ff team home. If a",
                "team can have more than one, they get names: /ff team sethome <name>. 0 turns them off.");
    }

    static void definePlayers(ModConfigSpec.Builder builder) {
        builder.comment("Homes that every player has for themselves, besides their team's (see [teams]).").push("playerHomes");
        ofPlayers = new HomeConfig(builder, "fusionfactions.configuration.playerHomes.maxHomes", "a home of their own",
                "How many homes every player can have. They set them with /ff sethome and go there with /ff home. If players can have more",
                "than one, they get names: /ff sethome <name>. 0 turns them off.");
        builder.pop();
    }

    public static HomeConfig ofTeams() {
        return ofTeams;
    }

    public static HomeConfig ofPlayers() {
        return ofPlayers;
    }

    // 0: off.
    public int maxHomes() {
        return get(this.maxHomes);
    }

    public int warmupTicks() {
        return get(this.warmupSeconds) * 20;
    }

    public int cooldownTicks() {
        return get(this.cooldownSeconds) * 20;
    }

    // Before the config is loaded (e.g. in the main menu) the defaults apply.
    private static <T> T get(ModConfigSpec.ConfigValue<T> value) {
        return ServerConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
