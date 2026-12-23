package com.cornspies.fusionfactions.missile;

import com.cornspies.fusionfactions.config.MissileConfig;

// A block entity that an EMP missile hits (DESIGN.md §6.6): it loses its FE, and missile blocks stop working until the
// given game time.
public interface EmpTarget {
    void empHit(long disabledUntil);

    // Ticks until a block works again, 0 if it does. An end further away than an EMP lasts doesn't count: the block was
    // copied with its data from a world with a later game time.
    static long remaining(long disabledUntil, long now) {
        long remaining = disabledUntil - now;
        return remaining > MissileConfig.maxEmpDisableTicks() ? 0L : Math.max(remaining, 0L);
    }

    // The new end for a block that is hit again.
    static long extend(long disabledUntil, long hitUntil, long now) {
        return remaining(disabledUntil, now) > hitUntil - now ? disabledUntil : hitUntil;
    }
}
