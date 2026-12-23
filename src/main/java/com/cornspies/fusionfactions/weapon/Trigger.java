package com.cornspies.fusionfactions.weapon;

import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.WeaponConfig;
import com.cornspies.fusionfactions.registry.ModAttachments;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// The trigger is the attack button (D37). The client only reports pressing and releasing it
// (TriggerPayload); the server fires from here, one check per player tick, with everything validated
// in WeaponItem. The state lives on the player entity, so it's gone after death or logout.
public final class Trigger {
    // A pull that comes while the gun isn't ready yet still counts for this many ticks, so fast clicks aren't lost.
    public static final int PULL_TICKS = 3;

    // Where a shot goes.
    public record Aim(float yaw, float pitch) {
        public static Aim of(Player player) {
            return new Aim(player.getYRot(), player.getXRot());
        }
    }

    // When which gun can fire again. It belongs to the player, not to the gun: otherwise a hotbar full of loaded shotguns
    // fires one blast per tick. Guns of the same kind share their fire interval; every other gun has to wait
    // WeaponConfig.switchTicks after a shot. The shooter's client keeps its own (client.WeaponClientEffects).
    public static final class Cooldowns {
        private final Map<Item, Long> nextShot = new IdentityHashMap<>();
        private @Nullable Item lastFired;
        private long othersFrom = Long.MIN_VALUE;

        public boolean isWaiting(Item weapon, long now) {
            return now < this.nextShot.getOrDefault(weapon, Long.MIN_VALUE) || weapon != this.lastFired && now < this.othersFrom;
        }

        public void fired(Item weapon, long now, int interval) {
            this.nextShot.put(weapon, now + interval);
            this.lastFired = weapon;
            this.othersFrom = now + WeaponConfig.switchTicks();
        }
    }

    // Per player, not saved.
    public static final class State {
        boolean held;
        // Ticks for which the last pull still counts. Semi-automatic weapons fire once per pull.
        int pullTicks;
        // Where the player looked when pulling: the shot of that pull goes there. The client kicks the view up as it
        // shows the shot, and that can get here before the shot is fired.
        @Nullable Aim pullAim;
        // Ticks since the trigger was pulled on this weapon (the gatling spins up first).
        int heldTicks;
        // The weapon the trigger was pulled on.
        @Nullable Item weapon;
        final Cooldowns cooldowns = new Cooldowns();
        // What players nearby were last told: the spin-up of the weapon whose trigger is held, 0 for none.
        int spinUpTicks;
    }

    public static void press(Player player) {
        State state = player.getData(ModAttachments.TRIGGER);
        if (state.held) {
            return;
        }
        state.held = true;
        state.pullTicks = PULL_TICKS;
        state.pullAim = Aim.of(player);
        state.heldTicks = 0;
        state.weapon = player.getMainHandItem().getItem();
    }

    // A click that starts and ends within one tick still fires: the pull counts on.
    public static void release(Player player) {
        State state = player.getExistingDataOrNull(ModAttachments.TRIGGER);
        if (state != null) {
            state.held = false;
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        tick(event.getEntity());
    }

    // Public for game tests, whose mock players don't tick.
    public static void tick(Player player) {
        State state = player.getExistingDataOrNull(ModAttachments.TRIGGER);
        if (state == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (state.held || state.pullTicks > 0) {
            if (!stack.is(state.weapon)) {
                // A pull is for the weapon it was made with, and another one has to spin up from the start.
                state.weapon = stack.getItem();
                state.heldTicks = 0;
                state.pullTicks = 0;
            }
            boolean waiting = stack.getItem() instanceof WeaponItem weapon && player.isAlive() && !player.isSpectator()
                    && weapon.triggerTick(level, player, stack, state);
            state.pullTicks = waiting ? Math.max(0, state.pullTicks - 1) : 0;
            state.heldTicks++;
        }
        // The spin-up sound plays only while the trigger is held (owner, 2026-11-07): nearby clients start it with the
        // spin-up and wind it down on release. The shooter's client follows its own trigger. Told from here, so a fast
        // clicker sends them one packet per tick at most.
        int spinUpTicks = state.held && stack.getItem() instanceof WeaponItem weapon ? weapon.stats(stack).spinUpTicks() : 0;
        if (spinUpTicks != state.spinUpTicks) {
            state.spinUpTicks = spinUpTicks;
            SpinPayload.broadcast(player, spinUpTicks);
        }
    }

    private Trigger() {
    }
}
