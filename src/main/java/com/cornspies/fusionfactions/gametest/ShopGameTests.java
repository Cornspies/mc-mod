package com.cornspies.fusionfactions.gametest;

import static com.cornspies.fusionfactions.gametest.HomeGameTests.assertDone;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.assertRefused;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.run;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.registry.ModTags;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.shop.Accounts;
import com.cornspies.fusionfactions.shop.Shop;
import com.cornspies.fusionfactions.shop.ShopEditPayload;
import com.cornspies.fusionfactions.shop.ShopMenu;
import com.cornspies.fusionfactions.shop.ShopOffer;
import com.cornspies.fusionfactions.shop.Shops;
import com.cornspies.fusionfactions.shop.ShopTerminalBlockEntity;
import com.cornspies.fusionfactions.shop.ShopTradePayload;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Money (D120) and shops (D121). Registered by WeaponGameTests.
public final class ShopGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("money_accounts", () -> ShopGameTests::accounts),
            TEST_FUNCTIONS.register("money_commands", () -> ShopGameTests::moneyCommands),
            TEST_FUNCTIONS.register("shop_trades", () -> ShopGameTests::trades),
            TEST_FUNCTIONS.register("shop_edits", () -> ShopGameTests::edits),
            TEST_FUNCTIONS.register("shop_files", () -> ShopGameTests::files),
            TEST_FUNCTIONS.register("shop_terminal", () -> ShopGameTests::terminal));

    // Nobody can have less than nothing or more than an account holds, and everyone starts with what the config says.
    private static void accounts(GameTestHelper helper) {
        Accounts accounts = Accounts.get(helper.getLevel().getServer());
        UUID player = UUID.randomUUID();
        helper.assertTrue(!accounts.take(player, 1L) && accounts.give(player, 100L) && !accounts.take(player, 101L) && accounts.take(player, 40L), "giving and taking");
        helper.assertTrue(!accounts.give(player, -1L) && !accounts.take(player, -1L), "amounts below 0 should be refused");
        helper.assertValueEqual(accounts.money(player), 60L, "money");
        helper.assertTrue(accounts.give(player, Accounts.MAX - 60L) && !accounts.give(player, 1L) && !accounts.give(player, Long.MAX_VALUE), "a full account");
        helper.assertValueEqual(accounts.money(player), Accounts.MAX, "money on a full account");

        ModConfigSpec.LongValue starting = ServerConfig.SPEC.getValues().get(List.of("shop", "startingMoney"));
        long before = starting.get();
        starting.set(250L);
        TestPlayer beginner = TestPlayers.joined(helper, "money_beginner", new BlockPos(3, 1, 3));
        starting.set(before);
        helper.assertValueEqual(accounts.money(beginner.getUUID()), 250L, "money at the beginning");
        helper.assertTrue(accounts.isDirty(), "the new account isn't saved yet");
        beginner.leave();
        helper.assertTrue(!accounts.isDirty(), "money should be saved when somebody leaves");
        helper.succeed();
    }

    // Operators give prizes, players only pay each other.
    private static void moneyCommands(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Accounts accounts = Accounts.get(server);
        TestPlayer winner = TestPlayers.joined(helper, "money_winner", new BlockPos(3, 1, 3));
        TestPlayer friend = TestPlayers.joined(helper, "money_friend", new BlockPos(3, 1, 3));
        accounts.set(winner.getUUID(), 0L);
        accounts.set(friend.getUUID(), 0L);

        run(winner, "ff money give money_winner 1000");
        helper.assertValueEqual(accounts.money(winner.getUUID()), 0L, "money after giving it to oneself");
        console(server, "ff money give money_winner 1500");
        helper.assertTrue(winner.wasTold("You received 1,500 Credits. You have 1,500 Credits now."), "the winner should be told: " + winner.messages);
        console(server, "ff money take money_winner 2000");
        console(server, "ff money take money_winner 500");
        helper.assertValueEqual(accounts.money(winner.getUUID()), 1000L, "money after taking too much, then some of it");
        run(winner, "ff money");
        helper.assertTrue(winner.wasTold("You have 1,000 Credits."), "their own money: " + winner.messages);

        run(winner, "ff pay money_friend 300");
        helper.assertTrue(winner.wasTold("You paid money_friend 300 Credits. You have 700 Credits left."), "the payer should be told: " + winner.messages);
        helper.assertTrue(friend.wasTold("money_winner has paid you 300 Credits."), "the other one as well: " + friend.messages);
        run(winner, "ff pay money_friend 701");
        helper.assertTrue(winner.wasTold("You only have 700 Credits."), "paying more than they have: " + winner.messages);
        run(winner, "ff pay money_winner 1");
        helper.assertTrue(winner.wasTold("You can't pay yourself."), "paying oneself: " + winner.messages);
        run(winner, "ff pay money_friend -5");
        run(winner, "ff pay money_friend 0");
        helper.assertTrue(accounts.money(winner.getUUID()) == 700L && accounts.money(friend.getUUID()) == 300L,
                "money: " + accounts.money(winner.getUUID()) + " and " + accounts.money(friend.getUUID()));

        friend.leave();
        console(server, "ff money set money_friend 42");
        helper.assertValueEqual(accounts.money(friend.getUUID()), 42L, "money of a player who is away");
        winner.leave();
        helper.succeed();
    }

    // Money, items and room have to be there. Nothing is lost if they aren't.
    private static void trades(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Accounts accounts = Accounts.get(server);
        TestPlayer player = TestPlayers.joined(helper, "shop_customer", new BlockPos(3, 1, 3));
        Inventory inventory = player.getInventory();
        accounts.set(player.getUUID(), 100L);
        assertDone(helper, Shops.get(server).create("test_trades", "Test"), "making a shop");
        assertDone(helper, Shops.get(server).save("test_trades", new Shop("Test", List.of(
                offer(Items.STONE, 64, 5L, 2L), offer(Items.IRON_SWORD, 1, 0L, 30L), offer(Items.DIAMOND, 1, 40L, 0L)), List.of())), "filling it");
        ShopMenu menu = open(helper, player, "test_trades");

        trade(menu, player, 0, true, 3);
        helper.assertValueEqual(inventory.countItem(Items.STONE), 192, "stone after buying three times 64");
        helper.assertValueEqual(accounts.money(player.getUUID()), 85L, "money after buying it");
        trade(menu, player, 2, true, 3);
        trade(menu, player, 2, false, 1);
        trade(menu, player, 0, true, 0);
        trade(menu, player, 0, true, -1);
        trade(menu, player, 0, true, Integer.MAX_VALUE);
        trade(menu, player, 3, true, 1);
        trade(menu, player, -1, true, 1);
        menu.trade(player, new ShopTradePayload(menu.containerId, menu.revision() - 1, 0, true, 1));
        helper.assertTrue(accounts.money(player.getUUID()) == 85L && inventory.countItem(Items.DIAMOND) == 0 && inventory.countItem(Items.STONE) == 192,
                "nothing should come of too little money, things the shop doesn't sell or buy, impossible numbers and old prices");

        // A used sword isn't as good as a new one, and 63 stone aren't 64.
        ItemStack used = new ItemStack(Items.IRON_SWORD);
        used.setDamageValue(1);
        inventory.add(used);
        trade(menu, player, 1, false, 1);
        inventory.add(new ItemStack(Items.IRON_SWORD));
        trade(menu, player, 1, false, 1);
        inventory.removeItem(inventory.findSlotMatchingItem(new ItemStack(Items.STONE)), 1);
        trade(menu, player, 0, false, 3);
        trade(menu, player, 0, false, 2);
        helper.assertTrue(inventory.countItem(Items.IRON_SWORD) == 1 && inventory.countItem(Items.STONE) == 63, "one new sword and two stacks of stone should be sold, not "
                + (2 - inventory.countItem(Items.IRON_SWORD)) + " and " + (191 - inventory.countItem(Items.STONE)));
        helper.assertValueEqual(accounts.money(player.getUUID()), 119L, "money after selling them");

        // Room for one more stack, and not for two.
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            inventory.setItem(slot, new ItemStack(slot == 7 ? Items.AIR : Items.DIRT));
        }
        trade(menu, player, 0, true, 2);
        helper.assertValueEqual(inventory.countItem(Items.STONE), 0, "stone without room for all of it");
        trade(menu, player, 0, true, 1);
        helper.assertValueEqual(inventory.countItem(Items.STONE), 64, "stone with just enough room");
        helper.assertValueEqual(accounts.money(player.getUUID()), 114L, "money in the end");

        console(server, "ff shop delete test_trades");
        helper.assertTrue(!menu.stillValid(player), "the menu of a shop that is gone should close");
        player.leave();
        helper.succeed();
    }

    // Only operators change a shop, and only in a way that makes sense.
    private static void edits(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TestPlayer player = TestPlayers.joined(helper, "shop_editor", new BlockPos(3, 1, 3));
        assertDone(helper, Shops.get(server).create("test_edits", "Test"), "making a shop");
        ShopMenu menu = open(helper, player, "test_edits");
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(5);
        player.getInventory().setItem(0, sword);
        // The hotbar comes last in the menu.
        int slot = 27;

        edit(menu, player, ShopEditPayload.Action.ADD, 0, slot, ItemStack.EMPTY, 1, 50L, 10L);
        helper.assertTrue(offers(server, "test_edits").isEmpty(), "a player shouldn't be able to change a shop");
        // On the test server, operators have no permissions by default.
        server.getPlayerList().op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());
        try {
            edit(menu, player, ShopEditPayload.Action.ADD, 0, slot, ItemStack.EMPTY, 1, 50L, 10L);
            edit(menu, player, ShopEditPayload.Action.ADD, 1, -1, new ItemStack(Items.STONE), 64, 5L, 0L);
            edit(menu, player, ShopEditPayload.Action.ADD, 99, -1, new ItemStack(Items.DIAMOND), 1, 0L, 20L);
            helper.assertValueEqual(offers(server, "test_edits"), List.of(new ShopOffer(ItemStackTemplate.fromStack(sword), 50L, 10L), offer(Items.STONE, 64, 5L, 0L),
                    offer(Items.DIAMOND, 1, 0L, 20L)), "offers");
            edit(menu, player, ShopEditPayload.Action.CHANGE, 1, -1, ItemStack.EMPTY, 32, 3L, 1L);
            edit(menu, player, ShopEditPayload.Action.REMOVE, 0, -1, ItemStack.EMPTY, 0, 0L, 0L);
            edit(menu, player, ShopEditPayload.Action.DOWN, 0, -1, ItemStack.EMPTY, 0, 0L, 0L);
            edit(menu, player, ShopEditPayload.Action.DOWN, 1, -1, ItemStack.EMPTY, 0, 0L, 0L);
            List<ShopOffer> changed = List.of(offer(Items.DIAMOND, 1, 0L, 20L), offer(Items.STONE, 32, 3L, 1L));
            helper.assertValueEqual(offers(server, "test_edits"), changed, "offers after changing, removing and moving some");

            // No price, a loss for the shop, too expensive, more than a stack, nothing at all, no such offer, and what has changed meanwhile.
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 1, 0L, 0L);
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 1, 5L, 6L);
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 1, ShopOffer.MAX_PRICE + 1L, 0L);
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 1, -1L, 0L);
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 65, 5L, 0L);
            edit(menu, player, ShopEditPayload.Action.CHANGE, 0, -1, ItemStack.EMPTY, 0, 5L, 0L);
            edit(menu, player, ShopEditPayload.Action.ADD, 0, -1, ItemStack.EMPTY, 1, 5L, 0L);
            edit(menu, player, ShopEditPayload.Action.REMOVE, 2, -1, ItemStack.EMPTY, 1, 5L, 0L);
            menu.edit(player, new ShopEditPayload(menu.containerId, menu.revision() - 1, ShopEditPayload.Action.REMOVE, 0, -1, ItemStack.EMPTY, 0, 0L, 0L));
            helper.assertValueEqual(offers(server, "test_edits"), changed, "offers after changes that make no sense");
        } finally {
            server.getPlayerList().deop(player.nameAndId());
            console(server, "ff shop delete test_edits");
            player.leave();
        }
        helper.succeed();
    }

    // What is in a file comes back from it. A mistake in one does as little harm as possible.
    private static void files(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Shops shops = Shops.get(server);
        try {
            console(server, "ff shop create Test_Files Things & \"stuff\"");
            assertRefused(helper, shops.create("test_files", "Again"), "There is a shop called test_files already.");
            assertRefused(helper, shops.create("no/slashes", "No"), "letters, digits, _ and -");
            assertRefused(helper, shops.create("con", "Windows can't have files called that"), "letters, digits, _ and -");
            ItemStack named = new ItemStack(Items.DIAMOND_PICKAXE);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Digger"));
            List<ShopOffer> offers = List.of(offer(Items.STONE, 64, 5L, 2L), new ShopOffer(ItemStackTemplate.fromStack(named), 900L, 0L));
            assertDone(helper, shops.save("test_files", shops.shop("test_files").withOffers(offers)), "filling it");
            shops.load();
            helper.assertValueEqual(shops.shop("test_files"), new Shop("Things & \"stuff\"", offers, List.of()), "the shop from its file");

            // By hand: a short form, an item of a mod that is gone, a price without sense.
            Files.writeString(shops.file("test_files"), """
                    {"title": "By Hand", "offers": [{"item": "minecraft:stick", "buy": 1}, {"item": {"id": "gone:thing", "count": 3}, "buy": 7},
                    {"item": "minecraft:dirt", "buy": 1, "sell": 2}, {"item": {"id": "minecraft:sand", "count": 16}, "sell": 4}]}""");
            List<Component> problems = shops.load();
            helper.assertTrue(problems.stream().anyMatch(problem -> problem.getString().equals("test_files: offer 2 is left out: there is no item called gone:thing")),
                    "a missing item should be named: " + problems.stream().map(Component::getString).toList());
            helper.assertTrue(problems.stream().filter(problem -> problem.getString().startsWith("test_files: offer ")).count() == 2L,
                    "two offers should be left out: " + problems.stream().map(Component::getString).toList());
            offers = List.of(offer(Items.STICK, 1, 1L, 0L), offer(Items.SAND, 16, 0L, 4L));
            helper.assertValueEqual(shops.shop("test_files").offers(), offers, "the other offers");
            assertDone(helper, shops.save("test_files", shops.shop("test_files").withTitle("In the Game")), "changing it in the game");
            helper.assertTrue(Files.readString(shops.file("test_files")).contains("gone:thing"), "what this server doesn't know should stay in the file");

            Files.writeString(shops.file("test_files"), "{\"title\": \"Half a fi");
            shops.load();
            helper.assertTrue(shops.shop("test_files") == null, "a shop with a broken file should be closed");
            assertRefused(helper, shops.error("test_files"), "its file can't be read");
            assertRefused(helper, shops.create("test_files", "New"), "already");
            helper.assertTrue(Files.readString(shops.file("test_files")).equals("{\"title\": \"Half a fi"), "nothing should overwrite a broken file");

            // Cheaper by the piece in one shop than another one pays.
            shops.create("test_files_2", "2");
            shops.create("test_files_3", "3");
            shops.save("test_files_2", new Shop("2", List.of(offer(Items.MACE, 1, 10L, 9L)), List.of()));
            shops.save("test_files_3", new Shop("3", List.of(offer(Items.MACE, 1, 20L, 10L)), List.of()));
            helper.assertTrue(shops.load().stream().noneMatch(problem -> problem.getString().contains("out of nothing with Mace")), "these prices are fine");
            shops.save("test_files_3", new Shop("3", List.of(offer(Items.MACE, 1, 20L, 11L)), List.of()));
            helper.assertTrue(shops.load().stream().anyMatch(problem -> problem.getString().contains("out of nothing with Mace: test_files_2 sells it for less than test_files_3")),
                    "buying for 10 and selling for 11 should be noticed");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            shops.file("test_files").toFile().delete();
            shops.delete("test_files_2");
            shops.delete("test_files_3");
            shops.load();
        }
        helper.succeed();
    }

    // The block opens its shop for whoever stands in front of it, and nothing can remove it.
    private static void terminal(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = new BlockPos(3, 1, 3);
        TestPlayer player = TestPlayers.joined(helper, "shop_visitor", pos.south(2));
        assertDone(helper, Shops.get(server).create("test_terminal", "Corner Shop"), "making a shop");
        console(server, "ff shop terminal test_terminal shop_visitor");
        ItemStack item = player.getInventory().getItem(0);
        helper.assertTrue(item.is(ModItems.SHOP_TERMINAL.get()), "the command should give a terminal, not " + item);
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.placeAt(player, item, pos.below(), Direction.UP);
        BlockPos at = helper.absolutePos(pos);
        BlockState state = level.getBlockState(at);
        helper.assertTrue(state.is(ModBlocks.SHOP_TERMINAL.get()), "it should be placed, not " + state);
        helper.assertValueEqual(state.getCloneItemStack(level, at, false).get(ModDataComponents.SHOP.get()), "test_terminal", "shop of a copy");
        helper.assertTrue(state.getDestroyProgress(player, level, at) == 0.0F && state.is(ModTags.MISSILE_IMMUNE) && state.is(BlockTags.WITHER_IMMUNE)
                && state.getPistonPushReaction() == PushReaction.IMMOVEABLE, "nobody should be able to break or move it");

        helper.useBlock(pos, player);
        helper.assertTrue(player.containerMenu instanceof ShopMenu && player.containerMenu.stillValid(player), "it should open the shop");
        player.setPos(player.position().add(0.0, 0.0, 12.0));
        helper.assertTrue(!player.containerMenu.stillValid(player), "the shop should close for somebody who walks away");
        player.closeContainer();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(helper.getBlockEntity(pos, ShopTerminalBlockEntity.class).title(), "Corner Shop", "title on the terminal"))
                .thenExecute(() -> {
                    console(server, "ff shop delete test_terminal");
                    helper.useBlock(pos, player);
                    helper.assertTrue(!(player.containerMenu instanceof ShopMenu), "there is nothing to open any more");
                    player.leave();
                })
                .thenSucceed();
    }

    private static ShopOffer offer(Item item, int count, long buy, long sell) {
        return new ShopOffer(new ItemStackTemplate(item, count), buy, sell);
    }

    private static List<ShopOffer> offers(MinecraftServer server, String shop) {
        return Shops.get(server).shop(shop).offers();
    }

    private static ShopMenu open(GameTestHelper helper, TestPlayer player, String shop) {
        console(helper.getLevel().getServer(), "ff shop open " + shop + " " + player.getScoreboardName());
        helper.assertTrue(player.containerMenu instanceof ShopMenu, "the shop should be open");
        // What the server does in the next tick: tells the client what the shop has.
        player.containerMenu.broadcastChanges();
        return (ShopMenu) player.containerMenu;
    }

    private static void trade(ShopMenu menu, TestPlayer player, int offer, boolean buy, int times) {
        menu.trade(player, new ShopTradePayload(menu.containerId, menu.revision(), offer, buy, times));
    }

    private static void edit(ShopMenu menu, TestPlayer player, ShopEditPayload.Action action, int offer, int slot, ItemStack item, int count, long buy, long sell) {
        menu.edit(player, new ShopEditPayload(menu.containerId, menu.revision(), action, offer, slot, item, count, buy, sell));
    }

    private static void console(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private ShopGameTests() {
    }
}
