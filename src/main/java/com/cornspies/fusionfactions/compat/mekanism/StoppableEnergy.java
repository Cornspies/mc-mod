package com.cornspies.fusionfactions.compat.mekanism;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.missile.EmpZone;

// What our mixins add to Mekanism's energy containers (mixin.mekanism): while they are in an EMP's zone, no energy gets in
// or out (D89).
public interface StoppableEnergy {
    @Nullable
    EmpZone fusionfactions$stoppedBy();

    void fusionfactions$setStoppedBy(EmpZone zone);

    default boolean fusionfactions$isStopped() {
        EmpZone zone = this.fusionfactions$stoppedBy();
        return zone != null && !zone.isOver();
    }
}
