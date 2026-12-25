package com.cornspies.fusionfactions.mixin.gregtech;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.registry.ModTags;
import com.gregtechceu.gtceu.common.machine.electric.WorldAcceleratorMachine;

import net.minecraft.world.level.block.entity.BlockEntity;

// GregTech's world accelerator lets the blocks next to it run many times as fast. A supply crate would open at once, and an
// interceptor would never have to reload (D91, D111).
@Mixin(WorldAcceleratorMachine.class)
abstract class WorldAcceleratorMachineMixin {
    @Inject(method = "canAccelerate", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$keepOff(BlockEntity block, CallbackInfoReturnable<Boolean> accelerated) {
        if (block.getBlockState().is(ModTags.NOT_ACCELERATED)) {
            accelerated.setReturnValue(false);
        }
    }
}
