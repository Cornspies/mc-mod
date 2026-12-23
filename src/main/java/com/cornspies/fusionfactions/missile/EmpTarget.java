package com.cornspies.fusionfactions.missile;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.power.EnergyBuffer;

// One of our block entities that an EMP shuts down (D89, DESIGN.md §6.6): all that have an FE buffer.
public interface EmpTarget {
    EnergyBuffer energy();

    // Ticks until a block works again, 0 if it does.
    static long remaining(long disabledUntil, long now) {
        return remaining(disabledUntil, now, MissileConfig.maxEmpDisableTicks());
    }

    // Ticks left of a pause that takes at most `longest` ticks. An end further away than that doesn't count: the block was
    // copied with its data from a world with a later game time.
    static long remaining(long until, long now, long longest) {
        long remaining = until - now;
        return remaining > longest ? 0L : Math.max(remaining, 0L);
    }
}
