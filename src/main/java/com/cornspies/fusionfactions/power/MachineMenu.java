package com.cornspies.fusionfactions.power;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

// A machine's menu: its slots at the given positions, the player's inventory below, and the machine's state as data
// slots. Shift clicking moves an item into the first machine slot that takes it. Output slots take nothing.
public class MachineMenu extends AbstractContainerMenu {
    public static final int INVENTORY_Y = 84;

    // A slot's position in the screen and what players can put into it. Checked on both sides, so it can't depend on the
    // machine itself; what hoppers may do is up to the machine (Container.canPlaceItem).
    public record SlotSpec(int x, int y, Predicate<ItemStack> accepts, boolean input) {
        public static SlotSpec input(int x, int y, Predicate<ItemStack> accepts) {
            return new SlotSpec(x, y, accepts, true);
        }

        public static SlotSpec output(int x, int y) {
            return new SlotSpec(x, y, stack -> false, false);
        }
    }

    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final Block block;
    private final int machineSlots;
    // Off while a screen shows something else in their place. Only on the client.
    private boolean slotsShown = true;

    public MachineMenu(MenuType<?> type, int containerId, Inventory inventory, Container container, ContainerData data, ContainerLevelAccess access,
            Block block, List<SlotSpec> slots) {
        super(type, containerId);
        checkContainerSize(container, slots.size());
        this.container = container;
        this.data = data;
        this.access = access;
        this.block = block;
        this.machineSlots = slots.size();
        for (int i = 0; i < slots.size(); i++) {
            SlotSpec spec = slots.get(i);
            this.addSlot(new Slot(container, i, spec.x(), spec.y(), spec.input() ? Slot.Section.INPUT : Slot.Section.RESULT) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return spec.accepts().test(stack);
                }

                @Override
                public boolean isActive() {
                    return MachineMenu.this.slotsShown;
                }
            });
        }
        this.addStandardInventorySlots(inventory, 8, INVENTORY_Y);
        this.addDataSlots(data);
    }

    public int data(int index) {
        return this.data.get(index);
    }

    public void showSlots(boolean shown) {
        this.slotsShown = shown;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        return this.container instanceof MachineBlockEntity machine && machine.clickButton(button);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        Slot slot = this.slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int inventoryEnd = this.slots.size();
        if (slotIndex < this.machineSlots) {
            if (!this.moveItemStackTo(stack, this.machineSlots, inventoryEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveToMachine(stack)) {
                int hotbarStart = inventoryEnd - 9;
                boolean inHotbar = slotIndex >= hotbarStart;
                if (!this.moveItemStackTo(stack, inHotbar ? this.machineSlots : hotbarStart, inHotbar ? hotbarStart : inventoryEnd, false)) {
                    return ItemStack.EMPTY;
                }
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    // To the slot that holds this item already, otherwise into the first free one: like hoppers, a shift-click doesn't
    // fill several slots with the same thing.
    private boolean moveToMachine(ItemStack stack) {
        int free = -1;
        for (int i = 0; i < this.machineSlots; i++) {
            Slot slot = this.slots.get(i);
            if (!slot.mayPlace(stack)) {
                continue;
            }
            if (ItemStack.isSameItemSameComponents(slot.getItem(), stack)) {
                return this.moveItemStackTo(stack, i, i + 1, false);
            }
            if (free < 0 && !slot.hasItem()) {
                free = i;
            }
        }
        return free >= 0 && this.moveItemStackTo(stack, free, free + 1, false);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, this.block);
    }
}
