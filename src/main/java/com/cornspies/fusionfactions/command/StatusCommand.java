package com.cornspies.fusionfactions.command;

import com.cornspies.fusionfactions.missile.Raids;
import com.cornspies.fusionfactions.supplydrop.SupplyDropCommands;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

// /ff status, for everyone (D95): the next supply crate, those that are out now, and when raids are open.
final class StatusCommand {
    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("status").executes(context -> run(context.getSource()));
    }

    private static int run(CommandSourceStack source) {
        SupplyDropCommands.status(source);
        source.sendSuccess(() -> Raids.describe(Raids.state(source.getServer())), false);
        return 1;
    }

    private StatusCommand() {
    }
}
