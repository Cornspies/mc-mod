package com.cornspies.fusionfactions.shop;

import java.util.Collection;
import java.util.Locale;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

// Money (D120), behind /ff:
//   money                                      how much one has
//   pay <player> <amount>                      gives some of it to somebody who is online
//   money give | take | set <players> <amount> for operators (Economy) and command blocks: prizes, for example. The players can be away.
//   money show <players>
public final class MoneyCommands {
    private enum Change {
        GIVE,
        TAKE,
        SET
    }

    public static LiteralArgumentBuilder<CommandSourceStack> money() {
        return Commands.literal("money")
                .executes(context -> own(context.getSource()))
                .then(change("give", Change.GIVE))
                .then(change("take", Change.TAKE))
                .then(change("set", Change.SET))
                .then(Commands.literal("show").requires(Economy.required()).then(Commands.argument("players", GameProfileArgument.gameProfile())
                        .executes(context -> show(context.getSource(), GameProfileArgument.getGameProfiles(context, "players")))));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> pay() {
        return Commands.literal("pay").then(Commands.argument("player", EntityArgument.player())
                .then(Commands.argument("amount", LongArgument.longArg(1L, Accounts.MAX))
                        .executes(context -> pay(context.getSource(), EntityArgument.getPlayer(context, "player"), LongArgument.getLong(context, "amount")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> change(String name, Change change) {
        return Commands.literal(name).requires(Economy.required()).then(Commands.argument("players", GameProfileArgument.gameProfile())
                .then(Commands.argument("amount", LongArgument.longArg(change == Change.SET ? 0L : 1L, Accounts.MAX))
                        .executes(context -> change(context.getSource(), GameProfileArgument.getGameProfiles(context, "players"), change,
                                LongArgument.getLong(context, "amount")))));
    }

    private static int own(CommandSourceStack source) throws CommandSyntaxException {
        long money = Accounts.get(source.getServer()).money(source.getPlayerOrException().getUUID());
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.money.own", Money.text(money)), false);
        return (int) Math.min(money, Integer.MAX_VALUE);
    }

    private static int show(CommandSourceStack source, Collection<NameAndId> players) {
        for (NameAndId player : players) {
            long money = Accounts.get(source.getServer()).money(player.id());
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.money.show", player.name(), Money.text(money)), false);
        }
        return players.size();
    }

    private static int change(CommandSourceStack source, Collection<NameAndId> players, Change change, long amount) {
        Accounts accounts = Accounts.get(source.getServer());
        int changed = 0;
        for (NameAndId player : players) {
            boolean done = switch (change) {
                case GIVE -> accounts.give(player.id(), amount);
                case TAKE -> accounts.take(player.id(), amount);
                case SET -> {
                    accounts.set(player.id(), amount);
                    yield true;
                }
            };
            Component money = Money.text(accounts.money(player.id()));
            String name = change.name().toLowerCase(Locale.ROOT);
            if (!done) {
                source.sendFailure(Component.translatable("commands.fusionfactions.money." + name + ".error", player.name(), money));
                continue;
            }
            changed++;
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.money." + name, Money.text(amount), player.name(), money), true);
            ServerPlayer online = source.getServer().getPlayerList().getPlayer(player.id());
            if (online != null) {
                online.sendSystemMessage(Component.translatable("fusionfactions.money." + name, Money.text(amount), money));
            }
        }
        return changed;
    }

    private static int pay(CommandSourceStack source, ServerPlayer player, long amount) throws CommandSyntaxException {
        ServerPlayer payer = source.getPlayerOrException();
        Accounts accounts = Accounts.get(source.getServer());
        Component error = null;
        if (player == payer) {
            error = Component.translatable("commands.fusionfactions.pay.error.self");
        } else if (accounts.money(payer.getUUID()) < amount) {
            error = Component.translatable("commands.fusionfactions.pay.error.money", Money.text(accounts.money(payer.getUUID())));
        } else if (!accounts.give(player.getUUID(), amount)) {
            error = Component.translatable("commands.fusionfactions.money.give.error", player.getDisplayName());
        }
        if (error != null) {
            source.sendFailure(error);
            return 0;
        }
        accounts.take(payer.getUUID(), amount);
        FusionFactions.LOGGER.info("{} paid {} {}", payer.getScoreboardName(), player.getScoreboardName(), amount);
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.pay", player.getDisplayName(), Money.text(amount),
                Money.text(accounts.money(payer.getUUID()))), false);
        player.sendSystemMessage(Component.translatable("fusionfactions.money.paid", payer.getDisplayName(), Money.text(amount)));
        return 1;
    }

    private MoneyCommands() {
    }
}
