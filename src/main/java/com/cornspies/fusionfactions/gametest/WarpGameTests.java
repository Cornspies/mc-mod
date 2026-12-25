package com.cornspies.fusionfactions.gametest;

import static com.cornspies.fusionfactions.gametest.HomeGameTests.assertDone;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.assertRefused;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.isAt;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.run;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.stand;
import static com.cornspies.fusionfactions.gametest.HomeGameTests.suggestions;

import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.command.ModeratorData;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.gametest.TestPlayers.TestPlayer;
import com.cornspies.fusionfactions.home.HomeTrip;
import com.cornspies.fusionfactions.home.Warps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// The server's warps (D119). The way there is the same as home (HomeGameTests). Registered by WeaponGameTests.
public final class WarpGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("warp_commands", () -> WarpGameTests::commands),
            TEST_FUNCTIONS.register("warp_trip", () -> WarpGameTests::trip));

    // Moderators set warps, on safe ground only, and remove them. Everyone sees them.
    private static void commands(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        BlockPos pos = new BlockPos(6000, 1, 2300);
        TestPlayer moderator = TestPlayers.offline(helper, "warp_mod");
        TestPlayer player = TestPlayers.offline(helper, "warp_player");
        ModeratorData.get(server).add(moderator.nameAndId());
        try {
            stand(helper, moderator, pos, Blocks.STONE);
            stand(helper, player, pos.east(3), Blocks.STONE);
            run(player, "ff setwarp test_hub");
            helper.assertTrue(!Warps.all(server).containsKey("test_hub"), "a player shouldn't be able to set a warp");
            run(moderator, "ff setwarp Test_Hub");
            helper.assertTrue(moderator.wasTold("Everyone can go there with /ff warp test_hub"), "the moderator should be told: " + moderator.messages);
            helper.assertValueEqual(Warps.all(server).get("test_hub").place().pos(), helper.absolutePos(pos), "place of the warp");
            helper.assertTrue(suggestions(player, "ff warp test_").equals(List.of("test_hub")) && suggestions(player, "warp test_").equals(List.of("test_hub")),
                    "both commands should complete its name");
            run(player, "ff warp");
            helper.assertTrue(player.wasTold("test_hub"), "the list should name it: " + player.messages);

            assertRefused(helper, new Warps(moderator).set("no spaces"), "letters, digits");
            stand(helper, moderator, pos.east(6), Blocks.LAVA);
            assertRefused(helper, new Warps(moderator).set("test_hub"), "solid, safe ground");
            assertRefused(helper, new Warps(player).go("test_nowhere"), "no warp called test_nowhere");
            run(player, "ff delwarp test_hub");
            helper.assertTrue(Warps.all(server).containsKey("test_hub"), "a player shouldn't be able to remove a warp");
            run(moderator, "ff delwarp TEST_HUB");
            helper.assertTrue(!Warps.all(server).containsKey("test_hub"), "the warp should be gone");
        } finally {
            ModeratorData.get(server).remove(moderator.getUUID());
        }
        helper.succeed();
    }

    // Standing still during the countdown, then there, and a short wait before the next one. If the warp moves meanwhile, nobody goes
    // to the old place.
    private static void trip(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        BlockPos market = new BlockPos(6000, 1, 2500);
        BlockPos start = market.east(300);
        TestPlayer owner = TestPlayers.offline(helper, "warp_owner");
        TestPlayer player = TestPlayers.joined(helper, "warp_guest", start);
        stand(helper, owner, market, Blocks.STONE);
        assertDone(helper, new Warps(owner).set("test_market"), "setting the warp");
        stand(helper, player, start, Blocks.STONE);
        run(player, "warp test_market");
        stand(helper, owner, market.east(5), Blocks.STONE);
        assertDone(helper, new Warps(owner).set("test_market"), "moving the warp");
        HomeTrip.tick(player);
        helper.assertTrue(player.wasTold("The warp test_market isn't there any more"), "a warp that has moved should interrupt it: " + player.messages);

        // With this countdown instead of the configured one, which other tests don't notice.
        ModConfigSpec.IntValue warmup = ServerConfig.SPEC.getValues().get(List.of("warps", "warpWarmupSeconds"));
        int before = warmup.get();
        warmup.set(2);
        run(player, "warp test_market");
        warmup.set(before);
        helper.onEachTick(() -> HomeTrip.tick(player));
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(player.wasTold("Going to test_market in 2s. Stand still."), "the countdown should show: " + player.messages);
                    helper.assertTrue(isAt(helper, player, start, 0.0), "the player should still be waiting");
                })
                .thenWaitUntil(() -> helper.assertTrue(isAt(helper, player, market.east(5), 0.5), "the player should be there, not at " + player.position()))
                .thenExecute(() -> {
                    helper.assertTrue(player.wasTold("Welcome to test_market"), "they should be told: " + player.messages);
                    assertRefused(helper, new Warps(player).go("test_market"), "again in 10s");
                    player.leave();
                    Warps.remove(server, "test_market");
                })
                .thenSucceed();
    }

    private WarpGameTests() {
    }
}
