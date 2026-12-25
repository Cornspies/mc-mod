package com.cornspies.fusionfactions.shop;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;

// The tools to make shops with (D121), behind /ff, for operators (Economy):
//   shop create <name> [<title>]       an empty one. Its offers are made in the open shop (client.ShopScreen) or in its file (Shops)
//   shop title <name> <title>
//   shop terminal <name> [<players>]   the block that opens it
//   shop open <name> [<players>]       opens it wherever they are, also from a command block
//   shop list, shop delete <name>, shop reload
public final class ShopCommands {
    private static final SuggestionProvider<CommandSourceStack> NAMES = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(Shops.get(server).all().keySet(), builder));

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("shop").requires(Economy.required())
                .then(Commands.literal("create").then(Commands.argument("name", StringArgument.word())
                        .executes(context -> create(context.getSource(), name(context), StringArgument.getString(context, "name")))
                        .then(title().executes(context -> create(context.getSource(), name(context), StringArgument.getString(context, "title"))))))
                .then(Commands.literal("title").then(existing().then(title()
                        .executes(context -> rename(context.getSource(), name(context), StringArgument.getString(context, "title"))))))
                .then(Commands.literal("terminal").then(forPlayers("terminal", (player, shop) ->
                        player.getInventory().placeItemBackInInventory(ShopTerminalBlockEntity.item(shop), Prediction.SERVER_ONLY))))
                .then(Commands.literal("open").then(forPlayers("open", (player, shop) -> open(player, shop, ContainerLevelAccess.NULL))))
                .then(Commands.literal("delete").then(existing().executes(context -> delete(context.getSource(), name(context)))))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("reload").executes(context -> reload(context.getSource())));
    }

    // Null: it's open. Otherwise the reason why not.
    static @Nullable Component open(ServerPlayer player, String name, ContainerLevelAccess access) {
        Shops shops = Shops.get(player.level().getServer());
        Shop shop = shops.shop(name);
        if (shop == null) {
            return shops.error(name);
        }
        player.openMenu(new SimpleMenuProvider((containerId, inventory, user) -> new ShopMenu(containerId, inventory, name, access), Component.literal(shop.title())));
        return null;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> existing() {
        return Commands.argument("name", StringArgument.word()).suggests(NAMES);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> title() {
        return Commands.argument("title", StringArgument.greedyString());
    }

    private static String name(CommandContext<CommandSourceStack> context) {
        return StringArgument.getString(context, "name").toLowerCase(Locale.ROOT);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> forPlayers(String command, BiConsumer<ServerPlayer, String> action) {
        return existing()
                .executes(context -> forPlayers(context.getSource(), command, List.of(context.getSource().getPlayerOrException()), name(context), action))
                .then(Commands.argument("players", EntityArgument.players())
                        .executes(context -> forPlayers(context.getSource(), command, EntityArgument.getPlayers(context, "players"), name(context), action)));
    }

    private static int forPlayers(CommandSourceStack source, String command, Collection<ServerPlayer> players, String name, BiConsumer<ServerPlayer, String> action) {
        Component error = Shops.get(source.getServer()).error(name);
        if (error != null) {
            return answer(source, error);
        }
        for (ServerPlayer player : players) {
            action.accept(player, name);
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop." + command, name, player.getDisplayName()), true);
        }
        return players.size();
    }

    private static int create(CommandSourceStack source, String name, String title) {
        Component error = title.length() > Shop.MAX_TITLE_LENGTH ? longTitle() : Shops.get(source.getServer()).create(name, title);
        if (error == null) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.create", name, link("/ff shop open " + name), link("/ff shop terminal " + name)), true);
        }
        return answer(source, error);
    }

    private static int rename(CommandSourceStack source, String name, String title) {
        Shops shops = Shops.get(source.getServer());
        Shop shop = shops.shop(name);
        Component error = shop == null ? shops.error(name) : title.length() > Shop.MAX_TITLE_LENGTH ? longTitle() : shops.save(name, shop.withTitle(title));
        if (error == null) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.title", name, title), true);
        }
        return answer(source, error);
    }

    private static Component longTitle() {
        return Component.translatable("commands.fusionfactions.shop.error.long_title", Shop.MAX_TITLE_LENGTH);
    }

    private static int delete(CommandSourceStack source, String name) {
        Shops shops = Shops.get(source.getServer());
        Component error = shops.shop(name) == null ? shops.error(name) : shops.delete(name);
        if (error == null) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.delete", name), true);
        }
        return answer(source, error);
    }

    private static int list(CommandSourceStack source) {
        Map<String, Shop> shops = Shops.get(source.getServer()).all();
        if (shops.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.list.empty", link("/ff shop create ")), false);
            return 0;
        }
        List<Component> entries = shops.entrySet().stream().<Component>map(shop -> Component.translatable("commands.fusionfactions.shop.list.entry",
                Component.literal(shop.getKey()).withStyle(style -> style.applyFormat(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent.SuggestCommand("/ff shop open " + shop.getKey()))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(shop.getValue().title())))),
                shop.getValue().offers().size())).toList();
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.list", ComponentUtils.formatList(entries, Component.literal(", "))), false);
        return shops.size();
    }

    private static int reload(CommandSourceStack source) {
        Shops shops = Shops.get(source.getServer());
        List<Component> problems = shops.load();
        problems.forEach(source::sendFailure);
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.shop.reload", shops.all().size()), true);
        return shops.all().size();
    }

    // A command to click on. It goes into the chat line first: running it at once would ask for confirmation, since it needs a
    // permission.
    private static Component link(String command) {
        return Component.literal(command.strip()).withStyle(style -> style.applyFormats(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                .withClickEvent(new ClickEvent.SuggestCommand(command)));
    }

    private static int answer(CommandSourceStack source, @Nullable Component error) {
        if (error != null) {
            source.sendFailure(error);
        }
        return error == null ? 1 : 0;
    }

    private ShopCommands() {
    }
}
