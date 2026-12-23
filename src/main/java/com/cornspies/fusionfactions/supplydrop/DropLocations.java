package com.cornspies.fusionfactions.supplydrop;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.cornspies.fusionfactions.config.ServerConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

// Picks landing spots inside the drop zone (D16, DESIGN.md §5.2 step 2).
final class DropLocations {
    private static final int MAX_ATTEMPTS = 16;
    // Space needed above the landing spot for the crate to fall through.
    private static final int MIN_HEADROOM = 16;

    static BlockPos zoneCenter(ServerLevel level) {
        return switch (ServerConfig.ZONE_MODE.get()) {
            case SPAWN -> worldSpawn(level);
            case CENTER -> new BlockPos(ServerConfig.ZONE_CENTER_X.getAsInt(), 0, ServerConfig.ZONE_CENTER_Z.getAsInt());
        };
    }

    // The world spawn if it's in this dimension, otherwise 0 / 0.
    static BlockPos worldSpawn(ServerLevel level) {
        GlobalPos spawn = level.getServer().getRespawnData().globalPos();
        return spawn.dimension() == level.dimension() ? spawn.pos() : BlockPos.ZERO;
    }

    // Tries random spots in the zone, one after the other. Their chunks are loaded, or generated, in the background: the
    // server doesn't wait for them.
    static CompletableFuture<Optional<BlockPos>> pick(ServerLevel level, RandomSource random) {
        return pick(level, random, MAX_ATTEMPTS);
    }

    private static CompletableFuture<Optional<BlockPos>> pick(ServerLevel level, RandomSource random, int attempts) {
        if (attempts <= 0) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        BlockPos center = zoneCenter(level);
        int radius = ServerConfig.ZONE_RADIUS.getAsInt();
        int x = center.getX() + random.nextIntBetweenInclusive(-radius, radius);
        int z = center.getZ() + random.nextIntBetweenInclusive(-radius, radius);
        if (isSpawnProtected(level, x, z)) {
            return pick(level, random, attempts - 1);
        }
        return surfaceAt(level, x, z).thenCompose(spot -> spot.isPresent() && isSafe(level, spot.get())
                ? CompletableFuture.completedFuture(spot)
                : pick(level, random, attempts - 1));
    }

    // Around the world spawn only operators can use blocks, so nobody else could open a crate there.
    private static boolean isSpawnProtected(ServerLevel level, int x, int z) {
        GlobalPos spawn = level.getServer().getRespawnData().globalPos();
        return level.getServer() instanceof DedicatedServer server && spawn.dimension() == level.dimension()
                && Math.max(Math.abs(x - spawn.pos().getX()), Math.abs(z - spawn.pos().getZ())) <= server.spawnProtectionRadius();
    }

    // The first free block above the ground at x / z, once its chunk is loaded. Empty if outside the world border or
    // without room above.
    static CompletableFuture<Optional<BlockPos>> surfaceAt(ServerLevel level, int x, int z) {
        if (!level.getWorldBorder().isWithinBounds(x, z)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        ChunkPos chunk = new ChunkPos(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        return level.getChunkSource().addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, chunk, 0)
                .thenApplyAsync(ignored -> loadedSurfaceAt(level, x, z), level.getServer());
    }

    static Optional<BlockPos> loadedSurfaceAt(ServerLevel level, int x, int z) {
        level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (y + MIN_HEADROOM > level.getMaxY()) {
            return Optional.empty();
        }
        return Optional.of(new BlockPos(x, y, z));
    }

    // Rejects water, lava, treetops and ground the crate can't sit on.
    private static boolean isSafe(ServerLevel level, BlockPos pos) {
        BlockPos groundPos = pos.below();
        BlockState ground = level.getBlockState(groundPos);
        return ground.getFluidState().isEmpty()
                && !ground.is(BlockTags.LEAVES)
                && ground.isFaceSturdy(level, groundPos, Direction.UP);
    }

    private DropLocations() {
    }
}
