package com.cornspies.fusionfactions.mixin.mekanism;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.mekanism.StoppableEnergy;
import com.cornspies.fusionfactions.missile.EmpZone;

import mekanism.common.content.matrix.MatrixEnergyContainer;

// The energy of an induction matrix: an EMP can stop it (MekanismEmp). How much it can still move this tick limits
// everything that goes in or out, also what it pushes out by itself.
@Mixin(MatrixEnergyContainer.class)
abstract class MatrixEnergyContainerMixin implements StoppableEnergy {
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

    @Inject(method = { "getRemainingInput()J", "getRemainingOutput()J" }, at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfoReturnable<Long> remaining) {
        if (this.fusionfactions$isStopped()) {
            remaining.setReturnValue(0L);
        }
    }
}
