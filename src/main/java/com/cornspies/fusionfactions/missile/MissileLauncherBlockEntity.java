package com.cornspies.fusionfactions.missile;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

// Missile launcher (D55): fires tiers I–II, one at a time, from its own block, which needs open sky above it. The missile
// it is loaded with stands on top of it (client.MissileLauncherRenderer).
public class MissileLauncherBlockEntity extends AbstractLauncherBlockEntity {
    // Holds two of the most expensive launches.
    private static final int ENERGY_CAPACITY = 400_000;

    // The missile clients see standing on it.
    private @Nullable MissileItem shown;

    public MissileLauncherBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.MISSILE_LAUNCHER.get(), pos, state, 1, ENERGY_CAPACITY);
    }

    public @Nullable MissileItem shown() {
        return this.shown;
    }

    // Tells clients when another missile is loaded.
    @Override
    public void setChanged() {
        super.setChanged();
        if (this.level instanceof ServerLevel level) {
            List<MissileItem> missiles = this.missiles(0);
            MissileItem missile = missiles.isEmpty() ? null : missiles.getFirst();
            if (missile != this.shown) {
                this.shown = missile;
                level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Shown", MissileItem.number(this.shown));
        return tag;
    }

    // From disk, or on clients from getUpdateTag.
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        List<MissileItem> missiles = this.missiles(0);
        this.shown = missiles.isEmpty() ? MissileItem.byNumber(input.getIntOr("Shown", 0)) : missiles.getFirst();
    }

    @Override
    protected MissileLauncherMenu.Layout layout() {
        return MissileLauncherMenu.Layout.LAUNCHER;
    }

    @Override
    protected int maxTier() {
        return MissileItem.LAUNCHER_MAX_TIER;
    }

    @Override
    protected int cooldownTicks() {
        return MissileConfig.launcherCooldownTicks();
    }

    @Override
    protected LaunchSite site(ServerLevel level) {
        return new LaunchSite(this.worldPosition, this.worldPosition.above(), 0);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container." + FusionFactions.MODID + ".missile_launcher");
    }
}
