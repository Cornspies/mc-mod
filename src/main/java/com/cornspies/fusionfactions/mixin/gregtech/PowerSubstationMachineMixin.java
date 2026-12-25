package com.cornspies.fusionfactions.mixin.gregtech;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cornspies.fusionfactions.compat.StoppableEnergy;
import com.gregtechceu.gtceu.api.misc.EnergyContainerList;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

// GregTech's power substation, between its hatches and its store, which an EMP can stop (PowerStationEnergyBankMixin).
@Mixin(PowerSubstationMachine.class)
abstract class PowerSubstationMachineMixin {
    @Shadow
    @Final
    private PowerSubstationMachine.PowerStationEnergyBank energyBank;

    @Inject(method = "transferEnergyTick", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfo info) {
        if (((StoppableEnergy) this.energyBank).fusionfactions$isStopped()) {
            info.cancel();
        }
    }

    // It gives its output hatches as much as they have room for, without a look at what they took. One that is in the zone
    // while the substation isn't takes nothing, and the energy would be lost.
    @Redirect(method = "transferEnergyTick", at = @At(value = "INVOKE", target = "Lcom/gregtechceu/gtceu/api/misc/EnergyContainerList;changeEnergy(J)J", ordinal = 1))
    private long fusionfactions$takeBack(EnergyContainerList hatches, long energy) {
        long taken = hatches.changeEnergy(energy);
        this.energyBank.fill(energy - taken);
        return taken;
    }
}
