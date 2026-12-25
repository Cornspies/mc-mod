package com.cornspies.fusionfactions.mixin.gregtech;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.StoppableEnergy;
import com.gregtechceu.gtceu.common.machine.trait.ConverterTrait;

// The FE side of GregTech's energy converters. It says it took what fits, also when its energy store is stopped by an EMP and
// takes nothing (GregTechEmp), so it would empty the network of cables it hangs on.
@Mixin(targets = "com.gregtechceu.gtceu.common.machine.trait.ConverterTrait$FEContainer")
abstract class ConverterTraitMixin {
    @Shadow
    @Final
    ConverterTrait this$0;

    @Inject(method = "receiveEnergy", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfoReturnable<Integer> moved) {
        if (((StoppableEnergy) this.this$0).fusionfactions$isStopped()) {
            moved.setReturnValue(0);
        }
    }
}
