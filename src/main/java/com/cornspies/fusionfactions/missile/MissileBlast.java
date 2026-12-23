package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.registry.ModTags;
import com.cornspies.fusionfactions.util.BlastPush;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// What happens on impact (DESIGN.md §6.6, D51, D52): explosive and breaching blasts, incendiary fire, EMP. Like a vanilla explosion, rays go out from the center
// and lose strength in every block they pass, by its blast resistance, so walls shield what is behind
// them. Missiles punch through blocks better than TNT, but hard blocks (obsidian class) stop them, and
// #fusionfactions:missile_immune never breaks. Broken blocks drop nothing; containers spill their contents.
// NeoForge's explosion events fire first, so claim mods that protect against explosions work too.
public final class MissileBlast {
    // Rays advance this far per step, in blocks.
    private static final float STEP = 0.3F;
    // Strength a ray loses per block of air. Sets the reach: power / AIR_LOSS blocks (about 5 / 7 / 9).
    static final float AIR_LOSS = 1.3F;
    // Share of a block's blast resistance a ray loses per block. Vanilla explosions lose about 3.3 times
    // the resistance per block, so missiles get through stone about 13 times better than TNT.
    private static final float RESISTANCE_FACTOR = 0.25F;
    // How often a ray varies in strength, like vanilla: 0.7 to 1.3 times the power.
    private static final float MIN_RAY = 0.7F;
    private static final float RAY_SPREAD = 0.6F;
    private static final int GRID = 16;
    // Incendiary missiles: how long entities in the fire radius burn, and 1 in how many spots catch fire.
    private static final float BURN_SECONDS = 8.0F;
    private static final int FIRE_CHANCE = 3;
    private static final int EMP_PARTICLES = 400;
    // How often an EMP asks a block for its FE per side: many give only so much at a time, and some never run out.
    private static final int MAX_DRAINS = 64;
    // What breaching missiles treat everything harder as: stone.
    private static final float BREACHED_RESISTANCE = 6.0F;
    // Players within this distance get the explosion effects and their knockback (vanilla sends 64).
    private static final double EFFECT_DISTANCE = 96.0;
    // The explosion sound carries this many blocks (16 per volume).
    private static final float SOUND_VOLUME = 16.0F;

    // The blocks a blast breaks, the explosion object their blocks get to see, and what happens once they are
    // broken (incendiary fire). The caller breaks the blocks over the next ticks (breakBlock), then runs after.
    public record Result(@Nullable Explosion explosion, List<BlockPos> blocks, @Nullable Runnable after) {
    }

    // Detonates a missile at center: hurts entities now and returns the rest. Null if a mod cancelled the
    // explosion (e.g. a claim mod).
    public static @Nullable Result detonate(ServerLevel level, MissileType type, int tier, Vec3 center, @Nullable Entity missile, @Nullable Shooter shooter) {
        DamageSource source = level.damageSources().source(ModDamageTypes.MISSILE, missile, shooter == null ? null : shooter.online(level.getServer()));
        return switch (type) {
            case EXPLOSIVE -> blast(level, source, center, MissileConfig.explosivePower(tier), false, 0, missile, shooter);
            case BREACHING -> blast(level, source, center, MissileConfig.breachingPower(tier), true, 0, missile, shooter);
            case INCENDIARY -> incendiary(level, source, center, tier, missile, shooter);
            case EMP -> emp(level, source, center, tier, missile);
        };
    }

    // Entities within fireRadius catch fire.
    private static @Nullable Result blast(ServerLevel level, DamageSource source, Vec3 center, float power, boolean breaching, int fireRadius,
            @Nullable Entity missile, @Nullable Shooter shooter) {
        // Our own blast, but the events and blocks get a vanilla explosion object to look at.
        ServerExplosion explosion = new ServerExplosion(level, missile, source, null, center, power, false, Explosion.BlockInteraction.DESTROY);
        if (EventHooks.onExplosionStart(level, explosion)) {
            return null;
        }
        List<BlockPos> blocks = affectedBlocks(level, explosion, center, power, breaching);
        float reach = power / AIR_LOSS;
        double size = Math.max(reach * 4.0, fireRadius * 2.0);
        List<Entity> entities = level.getEntities(missile, AABB.ofSize(center, size, size, size));
        EventHooks.onExplosionDetonate(level, explosion, entities, blocks);

        // The damage itself keeps to the rules for PvP and teams only while the shooter is online, and fire never does.
        Predicate<Entity> spared = entity -> shooter != null && entity instanceof ServerPlayer player && !shooter.canHarm(player);
        hurtEntities(level, explosion, source, center, reach, entities, spared);
        for (Entity entity : entities) {
            if (entity.distanceToSqr(center) <= fireRadius * fireRadius && !entity.fireImmune() && !spared.test(entity)) {
                entity.igniteForSeconds(BURN_SECONDS);
            }
        }
        effects(level, center, power, blocks.size());
        return new Result(explosion, inBreakingOrder(level, blocks), null);
    }

    // What hangs on other blocks goes first, or it would drop as an item when they are gone. From the top down, for plants
    // that grow on top of themselves.
    private static List<BlockPos> inBreakingOrder(ServerLevel level, List<BlockPos> blocks) {
        Map<BlockPos, Integer> order = new HashMap<>();
        for (BlockPos pos : blocks) {
            BlockState state = level.getBlockState(pos);
            // The half of a door or a bed that drops the item.
            boolean dropsForBoth = state.getValueOrElse(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER) == DoubleBlockHalf.LOWER
                    || state.getValueOrElse(BlockStateProperties.BED_PART, BedPart.FOOT) == BedPart.HEAD;
            boolean solid = state.isCollisionShapeFullBlock(level, pos);
            order.put(pos, dropsForBoth || state.getCollisionShape(level, pos).isEmpty() ? 0 : solid ? 2 : 1);
        }
        List<BlockPos> sorted = new ArrayList<>(blocks);
        sorted.sort(Comparator.<BlockPos>comparingInt(order::get).thenComparingInt(pos -> -pos.getY()));
        return sorted;
    }

    // A small blast that also sets entities on fire; fire spreads over the area once the blast's blocks are gone.
    private static @Nullable Result incendiary(ServerLevel level, DamageSource source, Vec3 center, int tier, @Nullable Entity missile,
            @Nullable Shooter shooter) {
        int radius = MissileConfig.incendiaryFireRadius(tier);
        Result blast = blast(level, source, center, MissileConfig.incendiaryPower(tier), false, radius, missile, shooter);
        return blast == null ? null : new Result(blast.explosion(), blast.blocks(), () -> spreadFire(level, source, center, radius, missile));
    }

    // Fire on about a third of the spots in the radius where fire can stay. The spots go through the explosion
    // event as well, so claim mods can keep fire off protected land.
    private static void spreadFire(ServerLevel level, DamageSource source, Vec3 center, int radius, @Nullable Entity missile) {
        List<BlockPos> spots = new ArrayList<>();
        BlockPos middle = BlockPos.containing(center);
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-radius, -radius, -radius), middle.offset(radius, radius, radius))) {
            if (pos.distSqr(middle) <= radius * radius && level.getRandom().nextInt(FIRE_CHANCE) == 0 && level.getBlockState(pos).isAir()
                    && BaseFireBlock.getState(level, pos).canSurvive(level, pos)) {
                spots.add(pos.immutable());
            }
        }
        ServerExplosion fire = new ServerExplosion(level, missile, source, null, center, radius, true, Explosion.BlockInteraction.DESTROY);
        EventHooks.onExplosionDetonate(level, fire, new ArrayList<>(), spots);
        for (BlockPos pos : spots) {
            if (level.getBlockState(pos).isAir()) {
                level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
            }
        }
    }

    // How far from its impact a missile does something, in blocks. Blasts themselves stay within the chunks around it.
    static int reach(MissileType type, int tier) {
        return switch (type) {
            case EMP -> MissileConfig.empRadius(tier);
            case INCENDIARY -> MissileConfig.incendiaryFireRadius(tier);
            default -> 0;
        };
    }

    // No block or entity damage: every block in the radius loses all its FE, and missile blocks there are
    // disabled for a while (EmpTarget). The explosion events hear of it with the blocks it is about to hit, so claim mods
    // can keep them out.
    private static @Nullable Result emp(ServerLevel level, DamageSource source, Vec3 center, int tier, @Nullable Entity missile) {
        int radius = MissileConfig.empRadius(tier);
        ServerExplosion pulse = new ServerExplosion(level, missile, source, null, center, radius, false, Explosion.BlockInteraction.DESTROY);
        if (EventHooks.onExplosionStart(level, pulse)) {
            return null;
        }
        List<BlockPos> blocks = new ArrayList<>();
        long disabledUntil = level.getGameTime() + MissileConfig.empDisableTicks(tier);
        BlockPos middle = BlockPos.containing(center);
        for (int chunkX = SectionPos.blockToSectionCoord(middle.getX() - radius); chunkX <= SectionPos.blockToSectionCoord(middle.getX() + radius); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(middle.getZ() - radius); chunkZ <= SectionPos.blockToSectionCoord(middle.getZ() + radius); chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    if (blockEntity.getBlockPos().distSqr(middle) <= radius * radius) {
                        blocks.add(blockEntity.getBlockPos());
                    }
                }
            }
        }
        EventHooks.onExplosionDetonate(level, pulse, new ArrayList<>(), blocks);
        for (BlockPos pos : blocks) {
            if (level.getBlockEntity(pos) instanceof EmpTarget target) {
                target.empHit(disabledUntil);
            }
            drainEnergy(level, pos);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, center.x, center.y + 1.0, center.z, EMP_PARTICLES, radius * 0.4, radius * 0.25,
                radius * 0.4, 0.3);
        level.sendParticles(ParticleTypes.END_ROD, true, true, center.x, center.y + 1.0, center.z, EMP_PARTICLES / 4, radius * 0.3, radius * 0.2,
                radius * 0.3, 0.1);
        level.playSound(null, center.x, center.y, center.z, ModSounds.MISSILE_EMP.get(), SoundSource.BLOCKS, SOUND_VOLUME, 1.0F);
        return new Result(null, List.of(), null);
    }

    // Takes all FE out of a block, from every side its energy handler is reachable from.
    private static void drainEnergy(ServerLevel level, BlockPos pos) {
        for (int i = -1; i < Direction.values().length; i++) {
            Direction side = i < 0 ? null : Direction.values()[i];
            EnergyHandler handler = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
            if (handler == null) {
                continue;
            }
            int drained = 1;
            for (int j = 0; j < MAX_DRAINS && drained > 0 && handler.getAmountAsLong() > 0; j++) {
                try (Transaction transaction = Transaction.openRoot()) {
                    drained = handler.extract(handler.getAmountAsInt(), transaction);
                    transaction.commit();
                }
            }
        }
    }

    // Blocks the blast breaks. Breaching missiles go through everything as if it were stone at most, water included, which
    // otherwise stops a blast like rock.
    static List<BlockPos> affectedBlocks(ServerLevel level, Explosion explosion, Vec3 center, float power, boolean breaching) {
        Set<BlockPos> result = new HashSet<>();
        double hard = MissileConfig.hardBlockResistance();
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                for (int z = 0; z < GRID; z++) {
                    if (x != 0 && x != GRID - 1 && y != 0 && y != GRID - 1 && z != 0 && z != GRID - 1) {
                        continue;
                    }
                    // One ray towards each point on the surface of a cube around the center.
                    Vec3 direction = new Vec3(x / (GRID - 1.0) * 2.0 - 1.0, y / (GRID - 1.0) * 2.0 - 1.0, z / (GRID - 1.0) * 2.0 - 1.0)
                            .normalize().scale(STEP);
                    float strength = power * (MIN_RAY + level.getRandom().nextFloat() * RAY_SPREAD);
                    Vec3 at = center;
                    while (strength > 0.0F) {
                        BlockPos pos = BlockPos.containing(at);
                        if (pos.getY() > level.getMaxY()) {
                            at = at.add(direction);
                            strength -= STEP * AIR_LOSS;
                            continue;
                        }
                        if (!level.isInWorldBounds(pos)) {
                            break;
                        }
                        BlockState state = level.getBlockState(pos);
                        FluidState fluid = level.getFluidState(pos);
                        if (!state.isAir() || !fluid.isEmpty()) {
                            if (state.is(ModTags.MISSILE_IMMUNE)) {
                                break;
                            }
                            float resistance = Math.max(state.getExplosionResistance(level, pos, explosion), fluid.getExplosionResistance());
                            if (breaching) {
                                resistance = Math.min(resistance, BREACHED_RESISTANCE);
                            } else if (resistance >= hard) {
                                break;
                            }
                            strength -= STEP * resistance * RESISTANCE_FACTOR;
                            if (strength > 0.0F && !state.isAir()) {
                                result.add(pos);
                            }
                        }
                        at = at.add(direction);
                        strength -= STEP * AIR_LOSS;
                    }
                }
            }
        }
        return new ArrayList<>(result);
    }

    // Damage and knockback with vanilla's formulas, over twice the blast's reach.
    private static void hurtEntities(ServerLevel level, ServerExplosion explosion, DamageSource source, Vec3 center, float reach, List<Entity> entities,
            Predicate<Entity> spared) {
        double diameter = reach * 2.0;
        for (Entity entity : entities) {
            if (entity.ignoreExplosion(explosion)) {
                continue;
            }
            double distance = Math.sqrt(entity.distanceToSqr(center)) / diameter;
            if (distance > 1.0) {
                continue;
            }
            double impact = (1.0 - distance) * ServerExplosion.getSeenPercent(center, entity);
            if (!spared.test(entity)) {
                entity.hurtServer(level, source, (float) ((impact * impact + impact) / 2.0 * 7.0 * diameter + 1.0));
            }
            double resistance = entity instanceof LivingEntity living ? living.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE) : 0.0;
            BlastPush.push(entity, entity.getEyePosition().subtract(center).normalize().scale(impact * (1.0 - resistance)));
            entity.onExplosionHit(explosion.getDirectSourceEntity());
        }
    }

    private static void effects(ServerLevel level, Vec3 center, float power, int blockCount) {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) < EFFECT_DISTANCE * EFFECT_DISTANCE) {
                // Vanilla's explosion packet: particles and the close-up bang.
                player.connection.send(new ClientboundExplodePacket(center, power, blockCount, Optional.of(ParticleTypes.EXPLOSION_EMITTER),
                        Optional.of(SoundEvents.GENERIC_EXPLODE), WeightedList.of()));
            }
        }
        // The far rumble, heard much further away than vanilla explosions.
        level.playSound(null, center.x, center.y, center.z, ModSounds.MISSILE_EXPLODE.get(), SoundSource.BLOCKS, SOUND_VOLUME, 1.0F);
        level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, center.x, center.y + 1.0, center.z, 30, power * 0.3, 0.5, power * 0.3, 0.02);
    }

    // Breaks one block of a blast. Shulker boxes, and whatever else is in the tag, drop as an item with their contents;
    // other containers spill their contents when their block entity is removed. Nothing else drops (D52).
    static void breakBlock(ServerLevel level, @Nullable Explosion explosion, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (explosion == null || state.isAir() || state.is(ModTags.MISSILE_IMMUNE)) {
            return;
        }
        if (state.is(ModTags.MISSILE_DROPS)) {
            // The block's own explosion code: a block of several parts knows which of them has the contents.
            state.onExplosionHit(level, pos, explosion, (stack, at) -> Block.popResource(level, at, stack));
        } else {
            state.onBlockExploded(level, pos, explosion);
        }
    }

    private MissileBlast() {
    }
}
