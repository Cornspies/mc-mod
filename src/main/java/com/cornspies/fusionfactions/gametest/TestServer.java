package com.cornspies.fusionfactions.gametest;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import com.cornspies.fusionfactions.FusionFactions;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// The server that runs the game tests never waits between two ticks, while light is calculated and chunks are loaded in the
// background. On a slow computer, such as GitHub's, hundreds of ticks can pass meanwhile, and tests that count ticks fail. Here
// every tick waits until both are done, so that a test takes the same number of ticks everywhere.
public final class TestServer {
    private static final long MAX_WAIT_NANOS = TimeUnit.MINUTES.toNanos(2);
    private static final int EDGE_CHUNK = SectionPos.blockToSectionCoord(Level.MAX_LEVEL_SIZE);

    private static boolean gaveUp;

    public static void waitForBackground(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!(server instanceof GameTestServer)) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            waitUntil(server, () -> chunksTick(level));
            // The light of loaded chunks comes first, and nothing is loaded at the edge of the world.
            CompletableFuture<?> light = level.getChunkSource().getLightEngine().waitForPendingTasks(EDGE_CHUNK, EDGE_CHUNK);
            waitUntil(server, light::isDone);
        }
    }

    // Mobs, bullets and rockets stand still in chunks that don't tick, and the framework only keeps the chunk going in which a
    // test starts. Where chunks begin is different for every test and every run. It lets go of all of them after the batch.
    static void keepTicking(GameTestHelper helper, BlockPos pos) {
        ChunkPos chunk = ChunkPos.containing(helper.absolutePos(pos));
        helper.getLevel().setChunkForced(chunk.x(), chunk.z(), true);
    }

    // Whether all chunks in which entities should move are ready for it, and the blocks in the chunks around them, too. Entities are
    // loaded during a tick, so while one waits this has to do it, as ServerLevel.waitForEntities does.
    private static boolean chunksTick(ServerLevel level) {
        level.getEntityManager().processPendingLoads();
        LongList chunks = new LongArrayList();
        level.getChunkSource().chunkMap.getDistanceManager().forEachEntityTickingChunk(chunks::add);
        return chunks.longStream().mapToObj(ChunkPos::unpack).allMatch(chunk -> level.areEntitiesActuallyLoadedAndTicking(chunk)
                && ChunkPos.rangeClosed(chunk, 1).allMatch(neighbor -> level.isPositionTickingWithEntitiesLoaded(neighbor.pack())));
    }

    private static void waitUntil(MinecraftServer server, BooleanSupplier condition) {
        long start = System.nanoTime();
        server.managedBlock(() -> {
            if (!gaveUp && System.nanoTime() - start > MAX_WAIT_NANOS) {
                FusionFactions.LOGGER.warn("Light or chunks aren't ready after two minutes, so the game tests go on without waiting for them");
                gaveUp = true;
            }
            return gaveUp || condition.getAsBoolean();
        });
    }

    private TestServer() {
    }
}
