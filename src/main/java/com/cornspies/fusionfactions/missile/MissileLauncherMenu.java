package com.cornspies.fusionfactions.missile;

import java.util.OptionalInt;
import java.util.stream.IntStream;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModMenuTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

// Menu of the missile launcher and the silo (DESIGN.md §6.4, §6.8): missile and designator slots, and the launch button.
// The server checks every launch again (AbstractLauncherBlockEntity.status), whatever the screen showed, and closes the
// menu on a launch, so whoever pressed the button sees it.
public class MissileLauncherMenu extends AbstractContainerMenu {
    public static final int LAUNCH_BUTTON = 0;

    // A launcher has one missile slot, a silo a row of them. The positions match the backgrounds from
    // tools/missile_textures.py.
    public enum Layout {
        LAUNCHER(1, 26, 35, 26, 57, 94),
        SILO(SiloControllerBlockEntity.MAGAZINE, 26, 20, 152, 20, 124);

        private final int missiles;
        private final int missileX;
        private final int missileY;
        private final int designatorX;
        private final int designatorY;
        private final int inventoryY;

        Layout(int missiles, int missileX, int missileY, int designatorX, int designatorY, int inventoryY) {
            this.missiles = missiles;
            this.missileX = missileX;
            this.missileY = missileY;
            this.designatorX = designatorX;
            this.designatorY = designatorY;
            this.inventoryY = inventoryY;
        }

        private MenuType<?> type() {
            return this == SILO ? ModMenuTypes.MISSILE_SILO.get() : ModMenuTypes.MISSILE_LAUNCHER.get();
        }

        private Block block() {
            return this == SILO ? ModBlocks.SILO_CONTROLLER.get() : ModBlocks.MISSILE_LAUNCHER.get();
        }
    }

    private final Layout layout;
    private final int inventoryStart;
    private final int hotbarStart;
    private final int inventoryEnd;
    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final BlockPos pos;

    // Client side: the position comes with the open-menu packet. It is where missiles start (for the distance shown).
    public MissileLauncherMenu(Layout layout, int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(layout, containerId, inventory, new SimpleContainer(layout.missiles + 1), new SimpleContainerData(AbstractLauncherBlockEntity.DATA_COUNT),
                ContainerLevelAccess.NULL, buffer.readBlockPos());
    }

    public MissileLauncherMenu(Layout layout, int containerId, Inventory inventory, Container container, ContainerData data,
            ContainerLevelAccess access, BlockPos pos) {
        super(layout.type(), containerId);
        checkContainerSize(container, layout.missiles + 1);
        checkContainerDataCount(data, AbstractLauncherBlockEntity.DATA_COUNT);
        this.layout = layout;
        this.container = container;
        this.data = data;
        this.access = access;
        this.pos = pos;
        int[] missileSlots = AbstractLauncherBlockEntity.missileSlots(layout.missiles);
        for (int i = 0; i < missileSlots.length; i++) {
            this.addSlot(new FilteredSlot(container, missileSlots[i], layout.missileX + i * 18, layout.missileY, "missile"));
        }
        this.addSlot(new FilteredSlot(container, AbstractLauncherBlockEntity.DESIGNATOR_SLOT, layout.designatorX, layout.designatorY, "designator"));
        this.inventoryStart = this.slots.size();
        this.hotbarStart = this.inventoryStart + 27;
        this.inventoryEnd = this.hotbarStart + 9;
        this.addStandardInventorySlots(inventory, 8, layout.inventoryY);
        this.addDataSlots(data);
    }

    public Layout layout() {
        return this.layout;
    }

    public BlockPos pos() {
        return this.pos;
    }

    // How far the loaded missiles reach: as far as the one with the shortest range. Empty if there are none.
    public OptionalInt range() {
        return IntStream.of(AbstractLauncherBlockEntity.missileSlots(this.layout.missiles)).mapToObj(slot -> this.container.getItem(slot).getItem())
                .filter(MissileItem.class::isInstance).mapToInt(missile -> MissileConfig.range(((MissileItem) missile).tier())).min();
    }

    public @Nullable GlobalPos target() {
        return TargetDesignatorItem.target(this.container.getItem(AbstractLauncherBlockEntity.DESIGNATOR_SLOT));
    }

    public LaunchStatus status() {
        return LaunchStatus.fromSynced(this.data.get(0), this.data.get(1));
    }

    // Stored energy, from 0 to 1.
    public float energy() {
        return this.data.get(2) / 1000.0F;
    }

    // Called on both sides: the screen only sends the click to the server if the client's menu accepts the
    // button, so it must say yes there too. Only the server launches.
    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId != LAUNCH_BUTTON) {
            return false;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        this.access.execute((level, blockPos) -> {
            if (level instanceof ServerLevel serverLevel && level.getBlockEntity(blockPos) instanceof AbstractLauncherBlockEntity launcher
                    && launcher.launch(serverLevel, serverPlayer).isReady()) {
                serverPlayer.closeContainer();
            }
        });
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        Slot slot = this.slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        // The missile slots come first, then the designator's.
        int designatorSlot = this.layout.missiles;
        if (slotIndex < this.inventoryStart) {
            if (!this.moveItemStackTo(stack, this.inventoryStart, this.inventoryEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof MissileItem) {
            if (!this.moveItemStackTo(stack, 0, designatorSlot, false)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof TargetDesignatorItem) {
            if (!this.moveItemStackTo(stack, designatorSlot, designatorSlot + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (slotIndex < this.hotbarStart) {
            if (!this.moveItemStackTo(stack, this.hotbarStart, this.inventoryEnd, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, this.inventoryStart, this.hotbarStart, false)) {
            return ItemStack.EMPTY;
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

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, this.layout.block());
    }

    // A slot that only takes what the launcher accepts there, with an empty-slot icon. The designator's and a silo's
    // missile slots hold one item each.
    private class FilteredSlot extends Slot {
        private final Identifier icon;

        FilteredSlot(Container container, int slot, int x, int y, String icon) {
            super(container, slot, x, y, Slot.Section.CONTAINER);
            this.icon = FusionFactions.id("container/missile_launcher/" + icon);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            // Also on the client, whose container takes anything.
            return this.getContainerSlot() == AbstractLauncherBlockEntity.DESIGNATOR_SLOT ? stack.getItem() instanceof TargetDesignatorItem
                    : stack.getItem() instanceof MissileItem;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return MissileLauncherMenu.this.layout == Layout.SILO || this.getContainerSlot() == AbstractLauncherBlockEntity.DESIGNATOR_SLOT ? 1
                    : super.getMaxStackSize(stack);
        }

        @Override
        public Identifier getNoItemIcon() {
            return this.icon;
        }
    }
}
