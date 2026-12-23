package com.cornspies.fusionfactions.supplydrop;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.command.GotoCommand;
import com.cornspies.fusionfactions.command.Moderation;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.util.Durations;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;

// For moderators (DESIGN.md §5.3):
//   /ff drop now [<rarity>|random [<x z>]]
//   /ff drop next | list | clear
public final class SupplyDropCommands {
    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        LiteralArgumentBuilder<CommandSourceStack> now = Commands.literal("now")
                .executes(context -> dropNow(context.getSource(), null, null));
        now.then(withPosition(Commands.literal("random"), null));
        for (CrateRarity rarity : CrateRarity.values()) {
            now.then(withPosition(Commands.literal(rarity.getSerializedName()), rarity));
        }

        return Commands.literal("drop")
                .requires(Moderation.required())
                .then(now)
                .then(Commands.literal("next").executes(context -> next(context.getSource())))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("clear").executes(context -> clear(context.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> withPosition(LiteralArgumentBuilder<CommandSourceStack> literal, @Nullable CrateRarity rarity) {
        return literal
                .executes(context -> dropNow(context.getSource(), rarity, null))
                .then(Commands.argument("position", ColumnPosArgument.columnPos())
                        .executes(context -> dropNow(context.getSource(), rarity, ColumnPosArgument.getColumnPos(context, "position"))));
    }

    private static int dropNow(CommandSourceStack source, @Nullable CrateRarity rarity, @Nullable ColumnPos at) {
        MinecraftServer server = source.getServer();
        CrateRarity chosen = rarity != null ? rarity : CrateRarity.pick(server.overworld().getRandom());
        SupplyDropManager.startDrop(server, chosen, at, result -> {
            ActiveDrop drop = result.drop();
            if (drop == null) {
                source.sendFailure(result.error() != null ? result.error() : Component.translatable("fusionfactions.drop.error.no_location"));
            } else {
                source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.now", drop.id(), drop.rarity().displayName(),
                        GotoCommand.position(drop.dimension(), drop.target())), true);
            }
        });
        return 1;
    }

    private static int next(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        if (!ServerConfig.ENABLED.getAsBoolean()) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.next.disabled"), false);
            return 0;
        }
        long ticks = SupplyDropData.get(server).ticksUntilNextDrop();
        Component time = Durations.ofTicks(ticks >= 0 ? ticks : SupplyDropManager.intervalTicks());
        if (SupplyDropManager.isScheduleRunning(server)) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.next", time), false);
        } else {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.next.paused", time,
                    ServerConfig.MIN_PLAYERS_ONLINE.getAsInt(), server.getPlayerCount()), false);
        }
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, ticks / 20));
    }

    // For everyone (D95): what the announcements said, as precisely as they did.
    public static void status(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        next(source);
        long now = server.overworld().getGameTime();
        for (ActiveDrop drop : SupplyDropData.get(server).drops()) {
            ServerLevel level = server.getLevel(drop.dimension());
            if (level != null) {
                source.sendSuccess(() -> Component.translatable("commands.fusionfactions.status.drop." + drop.phase().getSerializedName(),
                        drop.rarity().displayName(), DropAnnouncer.location(level, drop.position()), Durations.ofTicks(drop.phaseEndsAt() - now)), false);
            }
        }
    }

    private static int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        List<ActiveDrop> drops = SupplyDropData.get(server).drops();
        if (drops.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.list.empty"), false);
            return 0;
        }
        long now = server.overworld().getGameTime();
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.list", drops.size()), false);
        for (ActiveDrop drop : drops) {
            Component timeLeft = Durations.ofTicks(drop.phaseEndsAt() - now);
            String key = "commands.fusionfactions.drop.list." + drop.phase().getSerializedName();
            source.sendSuccess(() -> Component.translatable(key, drop.id(), drop.rarity().displayName(),
                    GotoCommand.position(drop.dimension(), drop.position()), drop.dimension().identifier().toString(), timeLeft), false);
        }
        return drops.size();
    }

    private static int clear(CommandSourceStack source) {
        int count = SupplyDropManager.clearAll(source.getServer());
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.drop.clear", count), true);
        return count;
    }

    private SupplyDropCommands() {
    }
}
