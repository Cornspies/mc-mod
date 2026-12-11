package com.cornspies.fusionfactions.missile;

import java.util.Objects;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

// What there is to see in a silo's hatch (D79): how far its doors are open and the missile standing in the shaft. The
// controller says which missile that is; nothing is saved. client.SiloRenderer draws it.
public class SiloHatchBlockEntity extends BlockEntity {
    // Per tick: the doors take 1.25 s to open or close, the next missile 0.75 s to rise into place.
    private static final float DOOR_SPEED = 1.0F / 25.0F;
    private static final float LIFT_SPEED = 1.0F / 15.0F;

    // Synced: the next missile to leave, and how many have left, so clients notice when another one takes its place.
    private @Nullable MissileItem missile;
    private int launched;
    // Client only: 0 closed to 1 open, and 0 below the floor of the shaft to 1 in place.
    private float doors;
    private float previousDoors;
    private float lift = 1.0F;
    private float previousLift = 1.0F;

    public SiloHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.SILO_HATCH.get(), pos, state);
        this.doors = this.previousDoors = state.getValue(SiloHatchBlock.OPEN) ? 1.0F : 0.0F;
    }

    void show(ServerLevel level, @Nullable MissileItem missile, int launched) {
        if (!Objects.equals(this.missile, missile) || this.launched != launched) {
            this.missile = missile;
            this.launched = launched;
            level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public @Nullable MissileItem missile() {
        return this.missile;
    }

    public float doors(float partialTicks) {
        return Mth.lerp(partialTicks, this.previousDoors, this.doors);
    }

    public float lift(float partialTicks) {
        return Mth.lerp(partialTicks, this.previousLift, this.lift);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SiloHatchBlockEntity hatch) {
        hatch.previousDoors = hatch.doors;
        hatch.previousLift = hatch.lift;
        hatch.doors = Mth.approach(hatch.doors, state.getValue(SiloHatchBlock.OPEN) ? 1.0F : 0.0F, DOOR_SPEED);
        hatch.lift = Mth.approach(hatch.lift, 1.0F, LIFT_SPEED);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Missile", MissileItem.number(this.missile));
        tag.putInt("Launched", this.launched);
        return tag;
    }

    // On clients, from getUpdateTag.
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.missile = MissileItem.byNumber(input.getIntOr("Missile", 0));
        int launched = input.getIntOr("Launched", 0);
        if (launched != this.launched) {
            this.launched = launched;
            this.lift = this.previousLift = 0.0F;
        }
    }
}
