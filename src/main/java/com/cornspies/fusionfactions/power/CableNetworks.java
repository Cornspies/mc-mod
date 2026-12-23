package com.cornspies.fusionfactions.power;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.PowerConfig;
import com.cornspies.fusionfactions.registry.ModAttachments;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

// The cable networks of one level (an attachment on the level, not saved). A network is built when FE first flows through
// one of its cables, and dropped when one of its cables or connections changes. Server thread only.
public final class CableNetworks {
    private final Map<BlockPos, CableNetwork> networks = new HashMap<>();

    // Something about the cable at pos changed: drops its network and those next to it.
    static void invalidate(ServerLevel level, BlockPos pos) {
        CableNetworks networks = level.getExistingDataOrNull(ModAttachments.CABLE_NETWORKS);
        if (networks != null) {
            networks.drop(networks.networks.get(pos));
            for (Direction side : Direction.values()) {
                networks.drop(networks.networks.get(pos.relative(side)));
            }
        }
    }

    private static CableNetwork get(ServerLevel level, BlockPos cable) {
        CableNetworks networks = level.getData(ModAttachments.CABLE_NETWORKS);
        CableNetwork network = networks.networks.get(cable);
        if (network == null || !network.isUpToDate()) {
            networks.drop(network);
            network = CableNetwork.build(level, cable);
            for (BlockPos pos : network.cables()) {
                networks.networks.put(pos, network);
            }
        }
        return network;
    }

    private void drop(@Nullable CableNetwork network) {
        if (network != null) {
            network.invalidate();
            for (BlockPos pos : network.cables()) {
                this.networks.remove(pos, network);
            }
        }
    }

    // The FE handler a cable shows on one side: whatever is pushed in goes to the network, never back to the block
    // on that side. A cable holds no FE itself.
    public static EnergyHandler handler(ServerLevel level, BlockPos cable, Direction side) {
        BlockPos source = cable.relative(side);
        return new EnergyHandler() {
            @Override
            public long getAmountAsLong() {
                return 0;
            }

            @Override
            public long getCapacityAsLong() {
                return PowerConfig.cableThroughput();
            }

            @Override
            public int insert(int amount, TransactionContext transaction) {
                return CableNetworks.get(level, cable).insert(source, amount, transaction);
            }

            @Override
            public int extract(int amount, TransactionContext transaction) {
                return 0;
            }
        };
    }
}
