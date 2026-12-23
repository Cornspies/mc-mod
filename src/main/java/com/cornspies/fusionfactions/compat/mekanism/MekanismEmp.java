package com.cornspies.fusionfactions.compat.mekanism;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.missile.EmpZone;

import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.content.matrix.MatrixEnergyContainer;
import mekanism.common.tile.TileEntityBoundingBlock;
import mekanism.common.tile.TileEntityQuantumEntangloporter;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.base.TileEntityUpdateable;
import mekanism.common.tile.transmitter.TileEntityUniversalCable;
import mekanism.common.util.EnergyUtils;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

// What an EMP does to Mekanism's blocks and gear (D89). Taking their energy wouldn't be enough: machines fill up again from
// their slots, cables and neighbors within the same tick. So their energy container is stopped as well (StoppableEnergy):
// they find no power and switch themselves off, and generators can't get rid of theirs.
public final class MekanismEmp {
    public static boolean isIts(BlockEntity block) {
        return block instanceof TileEntityUpdateable;
    }

    // Shuts a block down until the zone is over. first: the zone hasn't seen it before. False if it uses no energy.
    public static boolean hit(BlockEntity block, EmpZone zone, boolean first) {
        // Part of a machine larger than a block.
        BlockEntity main = block instanceof TileEntityBoundingBlock part ? part.getMainTile() : block;
        if (main instanceof TileEntityUniversalCable cable) {
            // The buffer of the whole network. The cables themselves go on: whatever they lead to in the zone takes nothing.
            return first && drain(cable.getTransmitter().getContainer());
        }
        if (!(main instanceof TileEntityMekanism tile)) {
            return false;
        }
        IEnergyContainer container = tile.getEnergyContainer();
        if (tile instanceof TileEntityQuantumEntangloporter) {
            // Shared with every other one on its frequency, wherever they are.
            return first && drain(container);
        }
        if (container instanceof StoppableEnergy stoppable) {
            EmpZone before = stoppable.fusionfactions$stoppedBy();
            if (before == null || before.end() < zone.end()) {
                // An induction matrix keeps its store, but gives nothing: it can hold a team's work of weeks.
                if (!(container instanceof MatrixEnergyContainer)) {
                    drain(container);
                }
                stoppable.fusionfactions$setStoppedBy(zone);
            }
        }
        return container != null;
    }

    private static boolean drain(@Nullable IEnergyContainer container) {
        // Creative energy cubes never run out.
        for (int i = 0; i < EmpZone.MAX_DRAINS && container != null && !container.isEmpty(); i++) {
            try (Transaction transaction = Transaction.openRoot()) {
                container.extract(Integer.MAX_VALUE, transaction, AutomationType.MANUAL);
                transaction.commit();
            }
        }
        return container != null;
    }

    // Takes FE out of any mod's energy handler. Mekanism's gear gives none away to others.
    public static int extract(EnergyHandler handler, int amount, TransactionContext transaction) {
        IEnergyContainer container = EnergyUtils.getEnergyContainer(handler);
        return container == null ? handler.extract(amount, transaction) : container.extract(amount, transaction, AutomationType.MANUAL);
    }

    private MekanismEmp() {
    }
}
