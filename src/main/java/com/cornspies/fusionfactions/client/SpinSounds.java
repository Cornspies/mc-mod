package com.cornspies.fusionfactions.client;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.weapon.SpinPayload;
import com.cornspies.fusionfactions.weapon.WeaponItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// The gatling's spin-up sound plays only while the trigger is held (owner, 2026-11-07). Releasing it early crossfades
// into a spin-down: the barrels coasting to a stop from the speed they had reached. Tapping again starts a new spin-up
// instead of piling up full-length sounds. The shooter's own client follows its trigger (WeaponKeys); other players'
// spin-ups come from the server (SpinPayload). The spin-up is pitched to the weapon's configured spin-up, so its whine
// always peaks as the first shot comes.
public final class SpinSounds {
    // The spin-up the sound is made for (gatling_spin in tools/sound_effects.py), in ticks.
    private static final float SOUND_SPIN_UP_TICKS = 20.0F;
    private static final float VOLUME = 0.8F;
    // The spin-up fades out over this many ticks after the release, while the spin-down fades in. It ends at zero
    // volume, so stopping it doesn't click.
    private static final int FADE_TICKS = 3;
    private static final double TICK_SECONDS = 0.05;
    // The sounds in tools/sound_effects.py, to start the spin-down at the spin-up's pitch. The spin-up (gatling_spin)
    // lasts 1.3 s and fades out over its last 0.25 s; its whine rises from 70 Hz by up to 520 Hz with a 0.45 s time
    // constant. The spin-down (gatling_spin_down) starts at 540 Hz. Keep these in step with the script.
    private static final double SPIN_SECONDS = 1.3;
    private static final double SPIN_TAIL_SECONDS = 0.25;
    private static final double WHINE_FROM_HZ = 70.0;
    private static final double WHINE_RISE_HZ = 520.0;
    private static final double WHINE_RISE_SECONDS = 0.45;
    private static final double SPIN_DOWN_HZ = 540.0;
    // Below this share of the spin-down's speed the barrels have barely turned: the whirr just fades.
    private static final double MIN_SPIN_DOWN_SPEED = 0.5;

    // The spin-up playing for each player, by entity id.
    private static final Map<Integer, Spin> PLAYING = new HashMap<>();

    public static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(SpinPayload.TYPE, SpinSounds::handle);
    }

    // Another player pulled or released the trigger.
    private static void handle(SpinPayload payload, IPayloadContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (payload.spinUpTicks() <= 0) {
            release(payload.playerId());
        } else if (minecraft.level != null && minecraft.level.getEntity(payload.playerId()) instanceof Player player) {
            start(player, payload.spinUpTicks(), () -> true);
        }
    }

    // The local player pulled the trigger. Registered after WeaponKeys.onClientTick, so this sees this tick's pull.
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && WeaponKeys.triggerPulled()) {
            int spinUpTicks = spinUpTicks(player);
            if (spinUpTicks > 0) {
                start(player, spinUpTicks, () -> WeaponKeys.triggerHeld() && spinUpTicks(player) > 0);
            }
        }
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PLAYING.clear();
    }

    // held: whether the trigger is still held. The local player's comes from WeaponKeys; for other players the server
    // says when it is released.
    private static void start(Player player, int spinUpTicks, BooleanSupplier held) {
        release(player.getId());
        Spin spin = new Spin(player, Mth.clamp(SOUND_SPIN_UP_TICKS / spinUpTicks, 0.5F, 2.0F), held);
        PLAYING.put(player.getId(), spin);
        Minecraft.getInstance().getSoundManager().play(spin);
    }

    private static void release(int playerId) {
        Spin spin = PLAYING.remove(playerId);
        if (spin != null) {
            spin.release();
        }
    }

    // The spin-up of the weapon in the player's main hand, 0 if it has none.
    private static int spinUpTicks(Player player) {
        ItemStack stack = player.getMainHandItem();
        return stack.getItem() instanceof WeaponItem weapon ? weapon.stats(stack).spinUpTicks() : 0;
    }

    // The barrels coast down from the speed they had reached when the trigger was released: the spin-down, pitched to
    // where the spin-up's whine was, and quieter after a short spin. Nothing once the spin-up sound is over.
    private static void spinDown(Player player, int ticks, float pitch) {
        double seconds = ticks * TICK_SECONDS * pitch;
        double tail = Mth.clamp((SPIN_SECONDS - seconds) / SPIN_TAIL_SECONDS, 0.0, 1.0);
        double whine = WHINE_FROM_HZ + WHINE_RISE_HZ * (1.0 - Math.exp(-seconds / WHINE_RISE_SECONDS));
        double speed = whine * pitch / SPIN_DOWN_HZ;
        if (tail <= 0.0 || speed < MIN_SPIN_DOWN_SPEED) {
            return;
        }
        float volume = (float) (VOLUME * Math.sqrt(Math.min(1.0, speed)) * tail);
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(ModSounds.GATLING_GUN_SPIN_DOWN.get(), SoundSource.PLAYERS, volume,
                (float) speed, SoundInstance.createUnseededRandom(), player.getX(), player.getY(), player.getZ()));
    }

    // Follows the player while the trigger is held. On release it starts the spin-down and fades out under it.
    private static final class Spin extends AbstractTickableSoundInstance {
        private final Player player;
        private final BooleanSupplier held;
        private boolean released;
        // Ticks the spin-up has played, and ticks since it started fading out.
        private int ticks;
        private int fadeTicks;

        Spin(Player player, float pitch, BooleanSupplier held) {
            super(ModSounds.GATLING_GUN_SPIN.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.player = player;
            this.held = held;
            this.volume = VOLUME;
            this.pitch = pitch;
            this.delay = 0;
            this.x = player.getX();
            this.y = player.getY();
            this.z = player.getZ();
        }

        void release() {
            this.released = true;
        }

        @Override
        public void tick() {
            if (this.player.isRemoved()) {
                this.stop();
                return;
            }
            this.ticks++;
            this.x = this.player.getX();
            this.y = this.player.getY();
            this.z = this.player.getZ();
            if (!this.released && !this.held.getAsBoolean()) {
                this.released = true;
            }
            if (this.released) {
                if (this.fadeTicks == 0) {
                    spinDown(this.player, this.ticks, this.pitch);
                }
                this.fadeTicks++;
                if (this.fadeTicks > FADE_TICKS) {
                    // Silent since the last tick.
                    this.stop();
                    return;
                }
                this.volume = VOLUME * (1.0F - (float) this.fadeTicks / FADE_TICKS);
            }
        }
    }

    private SpinSounds() {
    }
}
