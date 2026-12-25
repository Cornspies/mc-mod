package com.cornspies.fusionfactions.home;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.command.Moderation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;

// The server's warps (D119):
//   warp            lists them, to click on
//   warp <name>     goes to one
//   setwarp <name>, delwarp <name>   for moderators
// All behind /ff; the first two also as /warp, unless another mod has a command of that name.
public final class WarpCommands {
    private static final SuggestionProvider<CommandSourceStack> NAMES = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(Warps.all(server).keySet(), builder));

    public static LiteralArgumentBuilder<CommandSourceStack> go() {
        return Commands.literal("warp")
                .executes(context -> list(context.getSource()))
                .then(name().executes(context -> answer(context.getSource(),
                        new Warps(context.getSource().getPlayerOrException()).go(StringArgument.getString(context, "name")))));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> set() {
        return Commands.literal("setwarp").requires(Moderation.required()).then(name().executes(context -> {
            ServerPlayer player = context.getSource().getPlayerOrException();
            Warps warps = new Warps(player);
            String name = StringArgument.getString(context, "name").toLowerCase(Locale.ROOT);
            Component error = warps.set(name);
            if (error == null) {
                Home place = warps.all().get(name);
                context.getSource().sendSuccess(() -> Component.translatable("commands.fusionfactions.warp.set", name, place.position(), place.dimension()), true);
            }
            return answer(context.getSource(), error);
        }));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> remove() {
        return Commands.literal("delwarp").requires(Moderation.required()).then(name().executes(context -> {
            String name = StringArgument.getString(context, "name");
            Component error = Warps.remove(context.getSource().getServer(), name);
            if (error == null) {
                context.getSource().sendSuccess(() -> Component.translatable("commands.fusionfactions.warp.removed", name), true);
            }
            return answer(context.getSource(), error);
        }));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", StringArgument.word()).suggests(NAMES);
    }

    private static int answer(CommandSourceStack source, @Nullable Component error) {
        if (error != null) {
            source.sendFailure(error);
        }
        return error == null ? 1 : 0;
    }

    private static int list(CommandSourceStack source) {
        Map<String, Home> warps = Warps.all(source.getServer());
        if (warps.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.warp.error.none"), false);
            return 0;
        }
        List<Component> names = warps.entrySet().stream().map(warp -> link(warp.getKey(), warp.getValue())).toList();
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.warp.list", ComponentUtils.formatList(names, Component.literal(", "))), false);
        return names.size();
    }

    private static Component link(String name, Home place) {
        return Component.literal(name).withStyle(style -> style.applyFormats(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                .withClickEvent(new ClickEvent.RunCommand("/ff warp " + name))
                .withHoverEvent(new HoverEvent.ShowText(Component.translatable("commands.fusionfactions.warp.hover", name, place.position(), place.dimension()))));
    }

    private WarpCommands() {
    }
}
