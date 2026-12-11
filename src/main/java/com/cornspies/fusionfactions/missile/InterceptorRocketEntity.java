package com.cornspies.fusionfactions.missile;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.weapon.GuidedRocketEntity;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

// An interceptor's shot (DESIGN.md §6.9, D80): a fast rocket that steers at its missile. Whether it hits is decided when
// it is fired; one that misses streaks past the missile and bursts behind it. Moved by the server; clients draw it with
// its smoke trail. Not saved.
public class InterceptorRocketEntity extends Projectile {
    // Blocks per tick.
    private static final double SPEED = 4.0;
    private static final int MAX_AGE_TICKS = 80;
    // How far a rocket that misses passes the missile by, in blocks.
    private static final double MISS_MIN = 2.5;
    private static final double MISS_MAX = 4.5;
    // Added to the time a rocket should need before its missile stops counting on it.
    private static final int FLIGHT_MARGIN_TICKS = 5;
    // Blocks between smoke puffs of the trail.
    private static final double TRAIL_SPACING = 0.8;

    private int targetId = -1;
    private float damage;
    private BlockPos turret = BlockPos.ZERO;
    private MissileEntity.@Nullable Incoming incoming;
    // Where it aims, relative to the missile's middle: zero if it is going to hit.
    private Vec3 missBy = Vec3.ZERO;
    // Ticks until it bursts by itself, once it has missed or its missile is gone. -1 before that.
    private int fuse = -1;

    public InterceptorRocketEntity(EntityType<? extends InterceptorRocketEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    InterceptorRocketEntity(Level level, Vec3 start, MissileEntity target, BlockPos turret, float damage, float hitChance) {
        this(ModEntityTypes.INTERCEPTOR_ROCKET.get(), level);
        this.setPos(start);
        this.targetId = target.getId();
        this.turret = turret;
        this.damage = damage;
        Vec3 path = middle(target).subtract(start);
        this.setDeltaMovement(path.normalize().scale(SPEED));
        GuidedRocketEntity.faceAlong(this, path);
        RandomSource random = level.getRandom();
        if (random.nextFloat() >= hitChance) {
            // To a random side of its path.
            Vec3 side = path.normalize().cross(new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()));
            this.missBy = (side.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : side.normalize()).scale(MISS_MIN + random.nextDouble() * (MISS_MAX - MISS_MIN));
        }
        this.incoming = target.expect(damage * hitChance, (int) Math.ceil(path.length() / SPEED) + FLIGHT_MARGIN_TICKS);
    }

    static Vec3 middle(MissileEntity missile) {
        return missile.position().add(0.0, missile.getBbHeight() / 2.0, 0.0);
    }

    // The interceptor that fired it, if it is still there.
    @Nullable
    InterceptorBlockEntity interceptor() {
        return this.level().getBlockEntity(this.turret) instanceof InterceptorBlockEntity interceptor ? interceptor : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.fuse < 0) {
            MissileEntity target = this.target();
            if (target == null || !target.isPickable() || this.tickCount > MAX_AGE_TICKS) {
                this.flyOn(1 + this.random.nextInt(4));
            } else {
                this.steer(level, target);
                return;
            }
        }
        this.fly(level, this.getDeltaMovement());
        if (this.fuse-- <= 0) {
            level.sendParticles(ParticleTypes.EXPLOSION, true, true, this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            level.sendParticles(ParticleTypes.SMOKE, true, true, this.getX(), this.getY(), this.getZ(), 12, 0.2, 0.2, 0.2, 0.05);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.INTERCEPTOR_MISS.get(), SoundSource.BLOCKS, 4.0F, 1.0F);
            this.discard();
        }
    }

    private void steer(ServerLevel level, MissileEntity target) {
        Vec3 aim = middle(target).add(this.missBy);
        Vec3 toAim = aim.subtract(this.position());
        double distance = toAim.length();
        boolean hits = this.missBy == Vec3.ZERO;
        Vec3 step = distance < 1.0E-6 ? this.getDeltaMovement() : toAim.scale(SPEED / distance);
        this.setDeltaMovement(step);
        this.fly(level, hits && distance <= SPEED ? toAim : step);
        if (hits && (distance <= SPEED || this.getBoundingBox().inflate(0.5).intersects(target.getBoundingBox()))) {
            this.hit(level, target);
        } else if (!hits && distance <= SPEED) {
            this.flyOn(2 + this.random.nextInt(4));
        }
    }

    private void hit(ServerLevel level, MissileEntity target) {
        this.settle();
        level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), true, true, this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.EXPLOSION, true, true, this.getX(), this.getY(), this.getZ(), 3, 0.4, 0.4, 0.4, 0.0);
        level.sendParticles(ParticleTypes.FIREWORK, true, true, this.getX(), this.getY(), this.getZ(), 20, 0.1, 0.1, 0.1, 0.15);
        level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.INTERCEPTOR_HIT.get(), SoundSource.BLOCKS, 6.0F, 1.0F);
        target.hurtServer(level, this.damageSources().source(ModDamageTypes.MISSILE, this, this.getOwner()), this.damage);
        this.discard();
    }

    // Keeps going straight and bursts after some ticks: it missed, or there is nothing left to hit.
    private void flyOn(int ticks) {
        this.fuse = ticks;
        this.settle();
    }

    // One step, with smoke all along it: the trail hangs in the sky for a few seconds.
    private void fly(ServerLevel level, Vec3 step) {
        int puffs = Math.max(1, (int) Math.ceil(step.length() / TRAIL_SPACING));
        for (int i = 0; i < puffs; i++) {
            Vec3 at = this.position().add(step.scale(i / (double) puffs));
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.002);
        }
        level.sendParticles(ParticleTypes.FLAME, true, true, this.getX(), this.getY(), this.getZ(), 2, 0.05, 0.05, 0.05, 0.01);
        this.setPos(this.position().add(step));
        GuidedRocketEntity.faceAlong(this, step);
    }

    private @Nullable MissileEntity target() {
        return this.level().getEntity(this.targetId) instanceof MissileEntity missile ? missile : null;
    }

    // Its missile no longer counts on it.
    private void settle() {
        if (this.incoming != null) {
            this.incoming.over = true;
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        this.settle();
        super.remove(reason);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256.0 * 256.0;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
    }
}
