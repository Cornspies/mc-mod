package com.cornspies.fusionfactions.power;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.PowerConfig;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

// One set of connected cables and the blocks around them that take FE. FE pushed in is split evenly between those
// blocks, up to PowerConfig.cableThroughput() per tick for the whole network.
public final class CableNetwork {
    // A larger network is cut off here; FE only reaches the part found first.
    private static final int MAX_CABLES = 4096;
    private static final int LOOK_AGAIN_TICKS = 20;

    // A block next to the network that may take FE, with every side a cable touches. It is on the list even if it takes
    // none right now: other mods' machines can open a side later without a block change.
    private record Endpoint(BlockPos pos, List<BlockCapabilityCache<EnergyHandler, @Nullable Direction>> sides) {
        boolean takesEnergy() {
            for (BlockCapabilityCache<EnergyHandler, @Nullable Direction> side : this.sides) {
                if (side.getCapability() != null) {
                    return true;
                }
            }
            return false;
        }

        int insert(int amount, TransactionContext transaction) {
            int inserted = 0;
            for (int i = 0; i < this.sides.size() && inserted < amount; i++) {
                EnergyHandler handler = this.sides.get(i).getCapability();
                if (handler != null) {
                    inserted += handler.insert(amount - inserted, transaction);
                }
            }
            return inserted;
        }
    }

    private final ServerLevel level;
    private final Set<BlockPos> cables = new HashSet<>();
    private final List<Endpoint> endpoints = new ArrayList<>();
    // Chunks the network runs into that aren't loaded. Once one of them is, the network is out of date.
    private final LongSet openEnds = new LongOpenHashSet();
    private long lookAgainAt;
    private final Throughput throughput = new Throughput();
    private boolean valid = true;
    private int rotation;
    private boolean inserting;

    private CableNetwork(ServerLevel level) {
        this.level = level;
    }

    static CableNetwork build(ServerLevel level, BlockPos start) {
        CableNetwork network = new CableNetwork(level);
        // Somebody may still hold the handler of a cable that is gone.
        if (!(level.getBlockState(start).getBlock() instanceof CableBlock)) {
            return network;
        }
        Map<BlockPos, Endpoint> endpoints = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        network.cables.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            BlockPos cable = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos neighbor = cable.relative(side);
                if (network.cables.contains(neighbor)) {
                    continue;
                }
                if (!isLoaded(level, SectionPos.blockToSectionCoord(neighbor.getX()), SectionPos.blockToSectionCoord(neighbor.getZ()))) {
                    network.openEnds.add(ChunkPos.pack(neighbor));
                    continue;
                }
                BlockState state = level.getBlockState(neighbor);
                if (state.getBlock() instanceof CableBlock) {
                    if (network.cables.size() < MAX_CABLES) {
                        network.cables.add(neighbor);
                        queue.add(neighbor);
                    }
                } else if (state.hasBlockEntity() || level.getCapability(Capabilities.Energy.BLOCK, neighbor, side.getOpposite()) != null) {
                    endpoints.computeIfAbsent(neighbor, pos -> new Endpoint(pos, new ArrayList<>(1))).sides()
                            .add(BlockCapabilityCache.create(Capabilities.Energy.BLOCK, level, neighbor, side.getOpposite()));
                }
            }
        }
        network.endpoints.addAll(endpoints.values());
        network.lookAgainAt = level.getGameTime() + LOOK_AGAIN_TICKS;
        return network;
    }

    // Level.isLoaded is already true for a chunk that is still being read, and looking at a block in it would make the
    // whole server wait.
    private static boolean isLoaded(ServerLevel level, int chunkX, int chunkZ) {
        return level.getChunkSource().getChunkNow(chunkX, chunkZ) != null;
    }

    Set<BlockPos> cables() {
        return this.cables;
    }

    boolean isUpToDate() {
        long now = this.level.getGameTime();
        if (this.valid && !this.openEnds.isEmpty() && now >= this.lookAgainAt) {
            this.lookAgainAt = now + LOOK_AGAIN_TICKS;
            this.valid = this.openEnds.longStream().noneMatch(chunk -> isLoaded(this.level, ChunkPos.getX(chunk), ChunkPos.getZ(chunk)));
        }
        return this.valid;
    }

    void invalidate() {
        this.valid = false;
    }

    // Pushes FE from the block at source into the other blocks on the network, an even share each, and the rest to
    // whoever still takes it.
    int insert(BlockPos source, int amount, TransactionContext transaction) {
        if (this.inserting || amount <= 0) {
            return 0;
        }
        this.throughput.updateSnapshots(transaction);
        long now = this.level.getGameTime();
        if (now != this.throughput.tick) {
            this.throughput.tick = now;
            this.throughput.used = 0;
            this.rotation++;
        }
        int allowed = Math.min(amount, PowerConfig.cableThroughput() - this.throughput.used);
        if (allowed <= 0) {
            return 0;
        }
        List<Endpoint> targets = new ArrayList<>();
        for (int i = 0; i < this.endpoints.size(); i++) {
            Endpoint endpoint = this.endpoints.get(Math.floorMod(this.rotation + i, this.endpoints.size()));
            if (!endpoint.pos().equals(source) && endpoint.takesEnergy()) {
                targets.add(endpoint);
            }
        }
        int remaining = allowed;
        this.inserting = true;
        try {
            // Everyone gets the same share; whoever takes less (full, or a generator) is left out of the next round.
            while (remaining > 0 && !targets.isEmpty()) {
                int share = Math.max(1, remaining / targets.size());
                for (int i = 0; i < targets.size() && remaining > 0;) {
                    int offered = Math.min(share, remaining);
                    int taken = targets.get(i).insert(offered, transaction);
                    remaining -= taken;
                    if (taken < offered) {
                        targets.remove(i);
                    } else {
                        i++;
                    }
                }
            }
        } finally {
            this.inserting = false;
        }
        this.throughput.used += allowed - remaining;
        return allowed - remaining;
    }

    // FE carried this tick, rolled back with the transaction it was carried in.
    private static final class Throughput extends SnapshotJournal<long[]> {
        long tick = Long.MIN_VALUE;
        int used;

        @Override
        protected long[] createSnapshot() {
            return new long[] { this.tick, this.used };
        }

        @Override
        protected void revertToSnapshot(long[] snapshot) {
            this.tick = snapshot[0];
            this.used = (int) snapshot[1];
        }
    }
}
