package com.cornspies.fusionfactions.supplydrop;

import java.util.Set;

import org.jspecify.annotations.Nullable;

// Who has held the area around a supply crate, and for how long (D99, DESIGN.md §5.2 step 7). One side alone, a team or a player
// without one, runs the clock; an enemy stops it; a different side alone starts it anew; and it runs back while nobody is there.
public final class CrateHold {
    public enum State {
        // Nobody is there.
        EMPTY,
        // One side is, and its clock runs.
        HELD,
        // More than one side is.
        CONTESTED
    }

    private @Nullable String holder;
    private int ticks;
    private State state = State.EMPTY;

    // The sides that are there now. True once one has held the area long enough.
    public boolean tick(Set<String> sides, int elapsed, int needed) {
        if (sides.isEmpty()) {
            this.state = State.EMPTY;
            this.ticks = Math.max(0, this.ticks - elapsed);
        } else if (sides.size() > 1) {
            this.state = State.CONTESTED;
        } else {
            this.state = State.HELD;
            String side = sides.iterator().next();
            if (!side.equals(this.holder)) {
                this.holder = side;
                this.ticks = 0;
            }
            this.ticks += elapsed;
        }
        return this.state == State.HELD && this.ticks >= needed;
    }

    public State state() {
        return this.state;
    }

    public int ticks() {
        return this.ticks;
    }

    // The side whose clock it is, null if there was none yet.
    public @Nullable String holder() {
        return this.holder;
    }
}
