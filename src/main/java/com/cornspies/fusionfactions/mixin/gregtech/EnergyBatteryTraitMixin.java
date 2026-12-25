package com.cornspies.fusionfactions.mixin.gregtech;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.StoppableEnergy;

// The energy of GregTech's battery buffers and chargers. It is in their batteries, so they have ways of their own to move it,
// besides those of every machine (NotifiableEnergyContainerMixin).
@Mixin(targets = "com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine$EnergyBatteryTrait")
abstract class EnergyBatteryTraitMixin {
    @Inject(method = { "acceptEnergyFromNetwork", "removeEnergy" }, at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfoReturnable<Long> moved) {
        if (((StoppableEnergy) this).fusionfactions$isStopped()) {
            moved.setReturnValue(0L);
        }
    }

    @Inject(method = "serverTick", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stopOutput(CallbackInfo info) {
        if (((StoppableEnergy) this).fusionfactions$isStopped()) {
            info.cancel();
        }
    }
}
