package com.cornspies.fusionfactions.mixin.mekanism;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.mekanism.StoppableEnergy;
import com.cornspies.fusionfactions.missile.EmpZone;

import mekanism.api.AutomationType;
import mekanism.common.capabilities.energy.BasicEnergyContainer;

import net.neoforged.neoforge.transfer.transaction.TransactionContext;

// The energy of every machine, generator and energy cube: an EMP can stop it (MekanismEmp).
@Mixin(BasicEnergyContainer.class)
abstract class BasicEnergyContainerMixin implements StoppableEnergy {
    @Unique
    private @Nullable EmpZone fusionfactions$stoppedBy;

    @Override
    public @Nullable EmpZone fusionfactions$stoppedBy() {
        return this.fusionfactions$stoppedBy;
    }

    @Override
    public void fusionfactions$setStoppedBy(EmpZone zone) {
        this.fusionfactions$stoppedBy = zone;
    }

    @Inject(method = { "insert(ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;Lmekanism/api/AutomationType;)I",
            "extract(ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;Lmekanism/api/AutomationType;)I" }, at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(int amount, TransactionContext transaction, AutomationType type, CallbackInfoReturnable<Integer> moved) {
        if (this.fusionfactions$isStopped()) {
            moved.setReturnValue(0);
        }
    }
}
