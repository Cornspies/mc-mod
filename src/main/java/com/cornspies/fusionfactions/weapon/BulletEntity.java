package com.cornspies.fusionfactions.weapon;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.WeaponConfig;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

// A fast projectile with slight drop (D19). Damage uses our own damage type with the shooter as the
// causing entity and the bullet as the direct entity (§3.2.4), so team friendly-fire rules apply.
// Clients draw it as a small cyan pellet (client.BulletRenderer), with no trail or other effects in the air.
public class BulletEntity extends Projectile {
    private static final double GRAVITY = 0.01;
    // Gravity for bullets that water has slowed down, in water and after leaving it. Fast bullets barely
    // notice, but once drag has slowed one, it curves down: underwater it sinks (about 2 blocks per
    // second) until it reaches the ground, in air it drops in a short arc.
    private static final double GRAVITY_SLOWED = 0.04;
    // Underwater the bullet leaves a dense line of bubbles, one per this many blocks (at least one per tick),
    // so its short path is easy to follow.
    private static final double BUBBLE_SPACING = 0.3;
    // Bullets are drawn up to this far away (times the entity distance setting), not only within the 8 blocks
    // vanilla gives an entity this small.
    private static final double RENDER_DISTANCE = 96.0;
    // Same as vanilla arrows.
    private static final double WATER_INERTIA = 0.6;
    // A bullet that water has slowed keeps losing speed in air, so the more water it went through, the
    // sooner it comes down after leaving it.
    private static final double AIR_INERTIA_AFTER_WATER = 0.9;
    // Blocks per tick. Slower bullets are spent: they don't hurt anything and just drop to the ground.
    private static final double MIN_SPEED = 0.25;
    // A spent bullet sinking through deep water disappears after this many ticks at the latest.
    private static final int MAX_AGE_TICKS = 600;
    // A server velocity update has to turn the bullet by more than this (30 degrees) to be applied.
    private static final double MIN_TURN_COS = 0.866;

    // Headshots do this much more damage (D25).
    public static final float HEADSHOT_MULTIPLIER = 1.5F;
    // A hit counts as a headshot if it enters the target at most this far below its eyes, which matches
    // the head of a player (0.5 blocks, eyes about 0.2 below the top).
    private static final double HEAD_BELOW_EYES = 0.3;
    // How far in front of the middle the head of a swimming or gliding player begins, as a share of the hitbox's width.
    private static final double PRONE_HEAD_FROM_MIDDLE = 0.2;

    private float damage;
    private int lifetimeTicks = 60;
    private float knockback;
    private float armorPiercing;
    // Distance moved in the last tick, used to recognise position updates that are one tick behind.
    private double lastStep;
    // Set once the bullet has been in water. Stays set after it leaves the water.
    private boolean slowedByWater;
    // Set once the bullet is too slow to hurt anything. Stays set, also if it speeds up again by falling.
    private boolean spent;
    // Client only: where the client first saw the bullet, i.e. where it was fired from (for client.BulletRenderer).
    private @Nullable Vec3 origin;

    public BulletEntity(EntityType<? extends BulletEntity> type, Level level) {
        super(type, level);
    }

    BulletEntity(Level level, LivingEntity shooter, WeaponStats stats) {
        this(ModEntityTypes.BULLET.get(), level);
        this.setOwner(shooter);
        this.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
        this.damage = stats.damage();
        this.lifetimeTicks = stats.bulletLifetimeTicks();
        this.knockback = stats.knockback();
        this.armorPiercing = stats.armorPiercing();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    // Clients simulate bullets with the same physics from the same starting point, so they are already
    // where the server is. A server position that is slightly behind (about one tick of travel along
    // the flight direction) is just a late update, for example the sync the server sends in the spawn
    // tick. Snapping to it would pull the bullet back and leave a gap in its trail, so it's ignored.
    // Anything else, such as a deflection, still moves the client's bullet to the server's position.
    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return new InterpolationHandler.NoOpInterpolationHandler() {
            @Override
            public boolean interpolateTo(@Nullable PositionPath position, float yRot, float xRot, boolean hasRotation) {
                return position != null && BulletEntity.this.isOneTickBehind(position.endPosition());
            }
        };
    }

    // Velocity updates from the server are a tick late too. Only drag changes a bullet's speed, and the
    // client simulates that itself, so applying a late one would make the bullet too fast for a tick
    // and overshoot. Only updates that turn the bullet (a deflection) are applied.
    @Override
    public void lerpMotion(Vec3 movement) {
        Vec3 current = this.getDeltaMovement();
        boolean turns = current.lengthSqr() < 1.0E-6 || movement.lengthSqr() < 1.0E-6
                || movement.normalize().dot(current.normalize()) < MIN_TURN_COS;
        if (turns) {
            super.lerpMotion(movement);
        }
    }

    private boolean isOneTickBehind(Vec3 serverPosition) {
        Vec3 offset = serverPosition.subtract(this.position());
        return offset.dot(this.getDeltaMovement()) < 0.0 && offset.length() <= this.lastStep * 1.5 + 0.1;
    }

    @Override
    protected double getDefaultGravity() {
        return this.isInWater() || this.slowedByWater ? GRAVITY_SLOWED : GRAVITY;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return !this.spent && super.canHitEntity(entity) && !this.isSparedMate(entity);
    }

    // Bullets fly past players the shooter can't hurt (friendly fire off), like arrows, instead of stopping at them.
    private boolean isSparedMate(Entity entity) {
        return entity instanceof Player target && this.getOwner() instanceof Player shooter && !shooter.canHarmPlayer(target);
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 movement = this.getDeltaMovement();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit)) {
            ProjectileDeflection deflection = this.hitTargetOrDeflectSelf(hit);
            if (this.isRemoved()) {
                return;
            }
            if (deflection != ProjectileDeflection.NONE) {
                // It turns around where it was deflected, not behind it.
                this.setPos(hit.getLocation());
                return;
            }
        }
        boolean inWater = this.isInWater();
        if (this.level().isClientSide() && inWater) {
            int particles = Math.max(1, (int) Math.ceil(movement.length() / BUBBLE_SPACING));
            for (int i = 0; i < particles; i++) {
                double part = i / (double) particles;
                this.level().addParticle(ParticleTypes.BUBBLE,
                        this.getX() + movement.x * part, this.getY() + movement.y * part, this.getZ() + movement.z * part, 0.0, 0.0, 0.0);
            }
        }
        this.setPos(this.getX() + movement.x, this.getY() + movement.y, this.getZ() + movement.z);
        this.lastStep = movement.length();
        this.updateRotation();
        if (inWater) {
            // Water slows bullets like arrows, which limits their underwater range to about 9 blocks.
            this.setDeltaMovement(this.getDeltaMovement().scale(WATER_INERTIA));
            this.slowedByWater = true;
        } else if (this.slowedByWater) {
            this.setDeltaMovement(this.getDeltaMovement().scale(AIR_INERTIA_AFTER_WATER));
        }
        this.applyGravity();
        if (this.getDeltaMovement().lengthSqr() < MIN_SPEED * MIN_SPEED) {
            this.spent = true;
        }
        // Where entities don't tick, it would hang in the air and fly on when somebody comes near.
        if (this.level() instanceof ServerLevel level && !level.isPositionEntityTicking(this.blockPosition())) {
            this.discard();
        }
        // The normal lifetime only applies in flight. Spent bullets drop until they reach the ground (onHitBlock).
        if (!this.level().isClientSide() && (this.tickCount > MAX_AGE_TICKS || (!this.spent && this.tickCount > this.lifetimeTicks))) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level() instanceof ServerLevel level) {
            Entity target = result.getEntity();
            boolean headshot = isHeadshot(target, result.getLocation());
            DamageSource source = this.damageSources().source(ModDamageTypes.BULLET, this, this.getOwner());
            if (target.hurtServer(level, source, headshot ? this.damage * HEADSHOT_MULTIPLIER : this.damage)) {
                // The damage type has no vanilla knockback, so each weapon can set its own.
                if (target instanceof LivingEntity living) {
                    Vec3 push = this.getDeltaMovement();
                    if (this.knockback > 0.0F) {
                        living.knockback(this.knockback, -push.x, -push.z, source, this.damage);
                    }
                    GuidedRocketEntity.indicateDamage(living, -push.x, -push.z);
                }
                this.playHitMarker(target, headshot);
            }
            this.discard();
        }
    }

    // Where the bullet entered the target. Bullets coming in from above hit the head first.
    public static boolean isHeadshot(Entity target, Vec3 hitLocation) {
        if (!(target instanceof LivingEntity) || hitLocation.y < target.getEyeY() - HEAD_BELOW_EYES) {
            return false;
        }
        return switch (target.getPose()) {
            // Lying flat, the eyes are so low that nearly every hit is at their height. The head is at the front (D103).
            case SWIMMING, FALL_FLYING, SPIN_ATTACK -> hitLocation.subtract(target.position()).dot(Vec3.directionFromRotation(0.0F, target.getYRot()))
                    >= target.getBbWidth() * PRONE_HEAD_FROM_MIDDLE;
            default -> true;
        };
    }

    // Only the shooter hears it. Fake players (other mods' machines, test players) may have no connection.
    private void playHitMarker(Entity target, boolean headshot) {
        if (this.getOwner() instanceof ServerPlayer shooter && shooter.connection != null && target != shooter) {
            Holder<SoundEvent> sound = headshot ? ModSounds.WEAPON_HEADSHOT : ModSounds.WEAPON_HIT;
            shooter.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, shooter.getX(), shooter.getY(), shooter.getZ(),
                    0.6F, 1.0F, shooter.getRandom().nextLong()));
        }
    }

    // Armor piercing (D24): bullets ignore part of the target's armor. Only LivingIncomingDamageEvent is
    // early enough to change the armor reduction.
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof BulletEntity bullet && bullet.armorPiercing > 0.0F) {
            float kept = 1.0F - bullet.armorPiercing;
            event.getContainer().addModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * kept);
        }
    }

    // Every bullet costs a shield some durability (D84). Vanilla doesn't count hits of less than 3 damage at all: a shield
    // would hold off a gatling forever. Heavier hits cost what they do in vanilla.
    public static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!(event.getDamageSource().getDirectEntity() instanceof BulletEntity) || !event.getBlocked() || event.getBlockedDamage() <= 0.0F) {
            return;
        }
        int wear = event.shieldDamage();
        // Negative: what the shield itself makes of the damage, unless another mod has set something else.
        if (wear < 0) {
            ItemStack shield = event.getEntity().getItemBlockingWith();
            BlocksAttacks blocking = shield == null ? null : shield.get(DataComponents.BLOCKS_ATTACKS);
            wear = blocking == null ? 0 : blocking.itemDamage().apply(event.getBlockedDamage());
        }
        event.setShieldDamage(Math.max(wear, WeaponConfig.shieldDurabilityPerBullet()));
    }

    // The pellet just stops; only underwater a few bubbles show where it hit.
    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level() instanceof ServerLevel level) {
            if (this.isInWater()) {
                Vec3 at = result.getLocation();
                level.sendParticles(ParticleTypes.BUBBLE, at.x, at.y, at.z, 3, 0.05, 0.05, 0.05, 0.01);
            }
            this.discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        double range = RENDER_DISTANCE * getViewScale();
        return distanceSqr < range * range;
    }

    public @Nullable Vec3 origin() {
        return this.origin;
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        this.setDeltaMovement(packet.getMovement());
        this.origin = this.position();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putFloat("Damage", this.damage);
        output.putInt("Lifetime", this.lifetimeTicks);
        output.putFloat("Knockback", this.knockback);
        output.putFloat("ArmorPiercing", this.armorPiercing);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.damage = input.getFloatOr("Damage", 0.0F);
        this.lifetimeTicks = input.getIntOr("Lifetime", 60);
        this.knockback = input.getFloatOr("Knockback", 0.0F);
        this.armorPiercing = input.getFloatOr("ArmorPiercing", 0.0F);
    }
}
