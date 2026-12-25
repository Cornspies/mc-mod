package com.cornspies.fusionfactions.compat;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.missile.EmpZone;

// What our mixins add to the energy stores of Mekanism (mixin.mekanism) and GregTech (mixin.gregtech): while they are in an
// EMP's zone, no energy gets in or out (D89).
public interface StoppableEnergy {
    @Nullable
    EmpZone fusionfactions$stoppedBy();

    void fusionfactions$setStoppedBy(EmpZone zone);

    default boolean fusionfactions$isStopped() {
        EmpZone zone = this.fusionfactions$stoppedBy();
        return zone != null && !zone.isOver();
    }

    // Whether this EMP stops it for longer than an earlier one does.
    default boolean fusionfactions$isNew(EmpZone zone) {
        EmpZone before = this.fusionfactions$stoppedBy();
        return before == null || before.end() < zone.end();
    }
}
