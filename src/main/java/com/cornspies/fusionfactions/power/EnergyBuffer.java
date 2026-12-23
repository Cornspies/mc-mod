package com.cornspies.fusionfactions.power;

import com.cornspies.fusionfactions.missile.EmpTarget;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

// The FE buffer of one of our blocks. An EMP empties it and shuts it down for a while (D89): until that is over no FE gets
// in or out, so the block can't fill up again from a cable or a neighbor. Blocks ask isShutDown before they do anything.
public final class EnergyBuffer extends SimpleEnergyHandler {
    private final BlockEntity block;
    private long disabledUntil;

    public EnergyBuffer(BlockEntity block, int capacity, int maxInsert, int maxExtract) {
        super(capacity, maxInsert, maxExtract);
        this.block = block;
    }

    // An EMP hits the block; it works again at the given game time.
    public void shutDown(long until) {
        this.set(0);
        if (until - this.block.getLevel().getGameTime() > this.shutdownTicks()) {
            this.disabledUntil = until;
            this.block.setChanged();
        }
    }

    // Ticks until the block works again after an EMP, 0 if it does.
    public long shutdownTicks() {
        return this.block.getLevel() == null ? 0L : EmpTarget.remaining(this.disabledUntil, this.block.getLevel().getGameTime());
    }

    public boolean isShutDown() {
        return this.shutdownTicks() > 0;
    }

    // The same in seconds, for menus.
    public int shutdownSeconds() {
        return (int) Math.ceilDiv(this.shutdownTicks(), 20L);
    }

    // Stored FE in per mille, for a menu's gauge.
    public int perMille() {
        return (int) (1000L * this.getAmountAsLong() / Math.max(1L, this.getCapacityAsLong()));
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        return this.isShutDown() ? 0 : super.insert(amount, transaction);
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        return this.isShutDown() ? 0 : super.extract(amount, transaction);
    }

    @Override
    protected void onEnergyChanged(int previousAmount) {
        this.block.setChanged();
    }

    public void save(ValueOutput output) {
        this.serialize(output.child("Energy"));
        output.putLong("DisabledUntil", this.disabledUntil);
    }

    public void load(ValueInput input) {
        input.child("Energy").ifPresent(this::deserialize);
        this.disabledUntil = input.getLongOr("DisabledUntil", 0L);
    }
}
