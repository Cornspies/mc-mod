package com.cornspies.fusionfactions.client;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.weapon.Trigger;
import com.cornspies.fusionfactions.weapon.WeaponItem;
import com.cornspies.fusionfactions.weapon.WeaponStats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Cosmetic shot feedback on the shooter's own client (D22): recoil and the fire sound, shown right away instead of
// after a server round trip. It predicts the server's timing from the same stats; the server alone decides what is
// actually fired and hit. Guns have no muzzle flash or tracer: their pellets are the only thing to see (owner,
// 2026-11-07, client.BulletRenderer). A rocket launcher leaves a back blast; underwater the muzzle puffs bubbles.
public final class WeaponClientEffects {
    // After this many ticks without a shot, the server's count of rounds has arrived.
    private static final int COUNT_SETTLES_TICKS = 20;

    // Ticks this client has run.
    private static long clock;
    private static Trigger.Cooldowns cooldowns = new Trigger.Cooldowns();
    // Ticks for which the last pull still counts, and the weapon it was made with, as on the server (Trigger).
    private static int pullTicks;
    private static @Nullable Item pulledWeapon;
    // Rounds left in the weapon in hand. The server's count comes a moment late, so the last shots of a fast gun would
    // be shown twice; this one goes down with every shot shown.
    private static int rounds;
    private static int serverRounds;
    private static int countedSlot = -1;
    private static @Nullable Item countedWeapon;
    private static long lastShot;

    public static void onClientTick(ClientTickEvent.Post event) {
        clock++;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !(player.getMainHandItem().getItem() instanceof WeaponItem weapon)) {
            pullTicks = 0;
            countedSlot = -1;
            return;
        }
        ItemStack stack = player.getMainHandItem();
        WeaponStats stats = weapon.stats(stack);
        countRounds(player, stack);
        if (WeaponKeys.triggerPulled()) {
            pullTicks = Trigger.PULL_TICKS;
            pulledWeapon = weapon;
        } else if (weapon != pulledWeapon) {
            pullTicks = 0;
        }
        boolean pulled = pullTicks > 0;
        // Same rules as WeaponItem.triggerTick and tryFire.
        boolean wantsShot = (pulled || WeaponKeys.triggerHeld()) && !WeaponItem.isOffHandBusy(player)
                && WeaponItem.wantsShot(stats, pulled, WeaponKeys.triggerHeldTicks());
        if (wantsShot && cooldowns.isWaiting(weapon, clock)) {
            pullTicks = Math.max(0, pullTicks - 1);
            return;
        }
        pullTicks = 0;
        if (!wantsShot || WeaponItem.isReloading(stack) && !pulled || WeaponKeys.triggerHeldTicks() < stats.spinUpTicks() || rounds <= 0) {
            return;
        }
        cooldowns.fired(weapon, clock, stats.fireIntervalTicks());
        rounds--;
        lastShot = clock;
        shotEffects(minecraft.level, player, stats);
    }

    private static void countRounds(LocalPlayer player, ItemStack stack) {
        int synced = WeaponItem.getAmmo(stack);
        int slot = player.getInventory().getSelectedSlot();
        boolean settled = clock - lastShot > COUNT_SETTLES_TICKS;
        if (slot != countedSlot || stack.getItem() != countedWeapon || synced > serverRounds || synced < rounds || settled) {
            rounds = synced;
        }
        serverRounds = synced;
        countedSlot = slot;
        countedWeapon = stack.getItem();
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        cooldowns = new Trigger.Cooldowns();
    }

    private static void shotEffects(ClientLevel level, LocalPlayer player, WeaponStats stats) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        // Roughly where the gun's muzzle is: forward, a little right and down.
        Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
        Vec3 muzzle = eye.add(look.scale(0.7)).add(right.scale(0.3)).add(0.0, -0.2, 0.0);

        if (player.isUnderWater()) {
            // Water slows bullets down (see BulletEntity); the bullet's own bubble trail shows how far it gets.
            for (int i = 0; i < 6; i++) {
                level.addParticle(ParticleTypes.BUBBLE, muzzle.x, muzzle.y, muzzle.z, look.x * 0.2, look.y * 0.2, look.z * 0.2);
            }
        } else if (stats.guided()) {
            // A rocket leaves a back blast; the rocket draws its own trail.
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, eye.x - look.x * 0.8, eye.y - look.y * 0.8 - 0.1, eye.z - look.z * 0.8,
                        -look.x * 0.15 + (player.getRandom().nextDouble() - 0.5) * 0.1, 0.02, -look.z * 0.15 + (player.getRandom().nextDouble() - 0.5) * 0.1);
            }
            level.addParticle(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, look.x * 0.1, look.y * 0.1, look.z * 0.1);
        }

        // Recoil: a camera kick up and a little sideways (DESIGN.md §4.2). Zoomed in, it's scaled down so
        // it moves the scope picture as much as an unzoomed kick moves the normal view.
        float kick = stats.recoilDegrees() / WeaponAim.zoom();
        player.setXRot(Math.clamp(player.getXRot() - kick, -90.0F, 90.0F));
        player.setYRot(player.getYRot() + (player.getRandom().nextFloat() - 0.5F) * kick * 0.5F);

        WeaponAim.onShot();
        GunshotSounds.play(stats.fireSound().value(), player.position(), stats.soundRange());
    }

    private WeaponClientEffects() {
    }
}
