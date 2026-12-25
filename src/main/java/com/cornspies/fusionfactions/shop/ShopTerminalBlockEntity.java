package com.cornspies.fusionfactions.shop;

import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// Knows which shop its terminal opens, by name. Clients know the shop's title, which they show on it (client.ShopTerminalRenderer).
public class ShopTerminalBlockEntity extends BlockEntity {
    private static final int CHECK_INTERVAL_TICKS = 20;

    private String shop = "";
    private String title = "";

    public ShopTerminalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.SHOP_TERMINAL.get(), pos, state);
    }

    // A terminal for this shop, to be placed.
    public static ItemStack item(String shop) {
        ItemStack item = new ItemStack(ModItems.SHOP_TERMINAL.get());
        item.set(ModDataComponents.SHOP.get(), shop);
        return item;
    }

    ItemStack item() {
        return this.shop.isEmpty() ? new ItemStack(ModItems.SHOP_TERMINAL.get()) : item(this.shop);
    }

    public String title() {
        return this.title;
    }

    void open(ServerPlayer player, ContainerLevelAccess access) {
        Component error = this.shop.isEmpty() ? Component.translatable("fusionfactions.shop.terminal.no_shop") : ShopCommands.open(player, this.shop, access);
        if (error != null) {
            player.sendOverlayMessage(error);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, ShopTerminalBlockEntity terminal) {
        if (level.getGameTime() % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        Shop shop = Shops.get(level.getServer()).shop(terminal.shop);
        String title = shop == null ? "" : shop.title();
        if (!title.equals(terminal.title)) {
            terminal.title = title;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        this.shop = components.getOrDefault(ModDataComponents.SHOP.get(), "");
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!this.shop.isEmpty()) {
            components.set(ModDataComponents.SHOP.get(), this.shop);
        }
    }

    @Override
    public void removeComponentsFromTag(ValueOutput output) {
        output.discard("Shop");
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Shop", this.shop);
    }

    // From disk, or on clients from getUpdateTag.
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.shop = input.getStringOr("Shop", "");
        this.title = input.getStringOr("Title", "");
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Title", this.title);
        return tag;
    }
}
