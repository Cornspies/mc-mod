package com.cornspies.fusionfactions.mixin.gregtech;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.StoppableEnergy;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

// The store of GregTech's power substation: an EMP can stop it (GregTechEmp). Armor with a wireless charger takes its energy
// right out of here. Nothing goes in, either, but that is up to the substation (PowerSubstationMachineMixin): fill also
// moves the energy over when the substation is built anew.
@Mixin(PowerSubstationMachine.PowerStationEnergyBank.class)
abstract class PowerStationEnergyBankMixin implements StoppableEnergy {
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

    @Inject(method = "drain", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfoReturnable<Long> drained) {
        if (this.fusionfactions$isStopped()) {
            drained.setReturnValue(0L);
        }
    }
}
