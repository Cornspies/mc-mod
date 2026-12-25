package com.cornspies.fusionfactions.gametest;

import static com.cornspies.fusionfactions.gametest.HomeGameTests.run;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.shop.Accounts;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Money (D120) and shops (D121). Registered by WeaponGameTests.
public final class ShopGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("money_accounts", () -> ShopGameTests::accounts),
            TEST_FUNCTIONS.register("money_commands", () -> ShopGameTests::moneyCommands));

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
        beginner.leave();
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

    private static void console(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private ShopGameTests() {
    }
}
