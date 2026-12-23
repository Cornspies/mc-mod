package com.cornspies.fusionfactions.home;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

// home [<name>] | sethome [<name>] | delhome [<name>]: behind /ff for a player's own homes (D107), behind /ff team for the team's
// (D106). The name only matters if there can be more than one.
public final class HomeCommands {
    public static LiteralArgumentBuilder<CommandSourceStack> addTo(LiteralArgumentBuilder<CommandSourceStack> parent, Function<ServerPlayer, Homes> homes) {
        return parent
                .then(command("home", homes, Homes::go))
                .then(command("sethome", homes, Homes::set))
                .then(command("delhome", homes, Homes::remove));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command(String command, Function<ServerPlayer, Homes> homes,
            BiFunction<Homes, @Nullable String, @Nullable Component> action) {
        SuggestionProvider<CommandSourceStack> names = SuggestionProviders.serverOnly((server, context, builder) -> SuggestionContext.suggest(
                context.getSource().entity() instanceof ServerPlayer player ? homes.apply(player).all().keySet() : List.of(), builder));
        return Commands.literal(command)
                .executes(context -> run(context.getSource(), homes, action, null))
                .then(Commands.argument("name", StringArgument.word()).suggests(names)
                        .executes(context -> run(context.getSource(), homes, action, StringArgument.getString(context, "name"))));
    }

    private static int run(CommandSourceStack source, Function<ServerPlayer, Homes> homes, BiFunction<Homes, @Nullable String, @Nullable Component> action,
            @Nullable String name) throws CommandSyntaxException {
        Component error = action.apply(homes.apply(source.getPlayerOrException()), name);
        if (error != null) {
            source.sendFailure(error);
        }
        return error == null ? 1 : 0;
    }

    private HomeCommands() {
    }
}
