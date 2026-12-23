package com.cornspies.fusionfactions.missile;

import com.cornspies.fusionfactions.command.Moderation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

// For moderators (D96):
//   /ff raid open | close [<minutes>]
//   /ff raid auto
public final class RaidCommands {
    // A week.
    private static final int MAX_MINUTES = 7 * 24 * 60;

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("raid")
                .requires(Moderation.required())
                .then(mode("open", RaidData.Mode.OPEN))
                .then(mode("close", RaidData.Mode.CLOSED))
                .then(Commands.literal("auto").executes(context -> set(context.getSource(), RaidData.Mode.AUTO, 0)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> mode(String name, RaidData.Mode mode) {
        return Commands.literal(name)
                .executes(context -> set(context.getSource(), mode, 0))
                .then(Commands.argument("minutes", IntegerArgument.integer(1, MAX_MINUTES))
                        .executes(context -> set(context.getSource(), mode, IntegerArgument.getInteger(context, "minutes"))));
    }

    private static int set(CommandSourceStack source, RaidData.Mode mode, int minutes) {
        MinecraftServer server = source.getServer();
        Raids.set(server, mode, minutes);
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.raid." + mode.getSerializedName(), Raids.describe(Raids.state(server))), true);
        return 1;
    }

    private RaidCommands() {
    }
}
