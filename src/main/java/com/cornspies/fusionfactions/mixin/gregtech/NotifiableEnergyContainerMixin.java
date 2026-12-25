package com.cornspies.fusionfactions.mixin.gregtech;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cornspies.fusionfactions.compat.StoppableEnergy;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

// The energy of GregTech's machines, generators and hatches: an EMP can stop it (GregTechEmp).
@Mixin(NotifiableEnergyContainer.class)
abstract class NotifiableEnergyContainerMixin implements StoppableEnergy {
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

    @Inject(method = { "acceptEnergyFromNetwork", "changeEnergy" }, at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stop(CallbackInfoReturnable<Long> moved) {
        if (this.fusionfactions$isStopped()) {
            moved.setReturnValue(0L);
        }
    }

    // It gives a recipe nothing and takes nothing from it, so generators wait.
    @Inject(method = "handleRecipeInner", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stopRecipe(IO io, GTRecipe recipe, List<EnergyStack> left, boolean simulate, CallbackInfoReturnable<List<EnergyStack>> rest) {
        if (this.fusionfactions$isStopped()) {
            rest.setReturnValue(left);
        }
    }

    // The battery in the machine's slot would lose its energy to nothing.
    @Inject(method = "dischargeOrRechargeEnergyContainers", at = @At("HEAD"), cancellable = true)
    private void fusionfactions$stopBattery(CallbackInfoReturnable<Boolean> moved) {
        if (this.fusionfactions$isStopped()) {
            moved.setReturnValue(false);
        }
    }

    // Whatever waits for energy here sleeps until something changes, so it has to hear that the EMP is over.
    @Inject(method = "updateTick", at = @At("HEAD"))
    private void fusionfactions$wakeUp(CallbackInfo info) {
        if (this.fusionfactions$stoppedBy != null && this.fusionfactions$stoppedBy.isOver()) {
            this.fusionfactions$stoppedBy = null;
            ((NotifiableEnergyContainer) (Object) this).notifyListeners();
        }
    }
}
