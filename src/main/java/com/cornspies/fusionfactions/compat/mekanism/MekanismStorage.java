package com.cornspies.fusionfactions.compat.mekanism;

import org.jspecify.annotations.Nullable;

import mekanism.api.inventory.IInventorySlot;
import mekanism.common.content.qio.QIODriveData;
import mekanism.common.content.qio.QIOFrequency;
import mekanism.common.inventory.slot.CraftingWindowOutputInventorySlot;
import mekanism.common.inventory.slot.QIODriveSlot;
import mekanism.common.tile.TileEntityBoundingBlock;
import mekanism.common.tile.TileEntityPersonalStorage;
import mekanism.common.tile.TileEntityQuantumEntangloporter;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.prefab.TileEntityMultiblock;
import mekanism.common.tile.qio.TileEntityQIODriveArray;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;

// What missiles leave of Mekanism's blocks (D88). They keep what they hold when they are mined, but in an explosion all of
// it is gone. Its storage blocks are in #fusionfactions:missile_drops, so they drop as an item with their contents. Its
// machines spill the items in their slots, like every container (D52), and are lost with their fluids and chemicals.
public final class MekanismStorage {
    // No slot spills more stacks than this. Mekanism's hold one, but addons may have larger ones.
    private static final int MAX_STACKS = 64;

    // Where the machine is that the block at pos belongs to, for machines larger than a block; otherwise pos.
    public static BlockPos mainPos(ServerLevel level, BlockPos pos) {
        @Nullable BlockPos main = level.getBlockEntity(pos) instanceof TileEntityBoundingBlock part ? part.getMainPos() : null;
        return main == null ? pos : main;
    }

    // Right before a missile breaks the machine at pos. drops: it is going to drop as an item with its contents.
    public static void beforeBreak(ServerLevel level, BlockPos pos, boolean drops) {
        if (!(level.getBlockEntity(pos) instanceof TileEntityMekanism tile)) {
            return;
        }
        if (tile instanceof TileEntityQIODriveArray array) {
            saveDrives(array);
        }
        // A multiblock keeps its contents as long as one of its blocks is left, and a Quantum Entangloporter's belong to its
        // frequency. A personal chest without an owner (from a command, say) can't become an item with contents: Mekanism's
        // loot function would throw an exception.
        boolean elsewhere = tile instanceof TileEntityMultiblock<?> || tile instanceof TileEntityQuantumEntangloporter;
        if (!elsewhere && (!drops || tile instanceof TileEntityPersonalStorage && tile.getOwnerUUID() == null)) {
            spill(level, tile);
        }
    }

    // The items of a QIO network are counted by its frequency. What a drive holds is only written to it now and then.
    private static void saveDrives(TileEntityQIODriveArray array) {
        QIOFrequency frequency = array.getQIOFrequency();
        if (frequency == null) {
            return;
        }
        for (QIODriveSlot slot : array.getDriveSlots()) {
            QIODriveData data = frequency.getDriveData(slot.getKey());
            if (data != null) {
                slot.getKey().save(data);
            }
        }
    }

    private static void spill(ServerLevel level, TileEntityMekanism tile) {
        BlockPos pos = tile.getBlockPos();
        for (IInventorySlot slot : tile.getInventorySlots()) {
            // The result of a crafting grid is only a preview.
            if (slot.isEmpty() || slot instanceof CraftingWindowOutputInventorySlot) {
                continue;
            }
            ItemResource item = slot.resource();
            int left = (int) Math.min(slot.amountAsLong(), (long) MAX_STACKS * item.getMaxStackSize());
            slot.setContents(ItemResource.EMPTY, 0, null);
            while (left > 0) {
                ItemStack stack = item.toStack(Math.min(left, item.getMaxStackSize()));
                left -= stack.getCount();
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }

    private MekanismStorage() {
    }
}
