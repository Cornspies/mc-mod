package com.cornspies.fusionfactions.power;

import com.cornspies.fusionfactions.missile.EmpTarget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// What every machine has: its slots (which hoppers can reach, see WorldlyContainer), an FE buffer that other
// blocks and cables reach from any side, and a server tick.
public abstract class MachineBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer, EmpTarget {
    private static final int LIGHT_OUT_TICKS = 20;

    protected NonNullList<ItemStack> items;
    protected final EnergyBuffer energy;
    private final int[] allSlots;
    // Starts as if it had been idle for long.
    private int idleTicks = LIGHT_OUT_TICKS;

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int slots, int capacity, int maxInsert, int maxExtract) {
        super(type, pos, state);
        this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
        this.allSlots = new int[slots];
        for (int i = 0; i < slots; i++) {
            this.allSlots[i] = i;
        }
        this.energy = new EnergyBuffer(this, capacity, maxInsert, maxExtract);
    }

    @Override
    public EnergyBuffer energy() {
        return this.energy;
    }

    public abstract void serverTick(ServerLevel level);

    // A player pressed a button in the machine's screen. False if there is no such button.
    protected boolean clickButton(int button) {
        return false;
    }

    // Lights the machine's front while it works. Called every tick. The light goes out a second after the last work, or a
    // machine that gets too little power would flicker, and every change is a block update.
    protected void setLit(boolean lit) {
        this.idleTicks = lit ? 0 : Math.min(this.idleTicks + 1, LIGHT_OUT_TICKS);
        BlockState state = this.getBlockState();
        if (this.level != null && state.hasProperty(MachineBlock.LIT) && state.getValue(MachineBlock.LIT) != lit
                && (lit || this.idleTicks >= LIGHT_OUT_TICKS)) {
            this.level.setBlock(this.worldPosition, state.setValue(MachineBlock.LIT, lit), 3);
        }
    }

    // Whether it has worked within the last second.
    protected boolean isWorking() {
        return this.idleTicks < LIGHT_OUT_TICKS;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return this.allSlots;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return this.canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return true;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
        this.energy.save(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
        this.energy.load(input);
    }

    @Override
    public int getContainerSize() {
        return this.allSlots.length;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }
}
