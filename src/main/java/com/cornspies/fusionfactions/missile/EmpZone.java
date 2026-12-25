package com.cornspies.fusionfactions.missile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.compat.gregtech.GregTechEmp;
import com.cornspies.fusionfactions.compat.mekanism.MekanismEmp;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.registry.ModTags;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

// Where an EMP missile went off (D89, DESIGN.md §6.6): for a while, nothing in its radius has any power. The pulse empties
// our blocks, Mekanism's and GregTech's and shuts them down. Until the time is over the same happens to whatever is placed
// or loaded there, so breaking a block and placing it again doesn't help. Other mods' blocks only lose the FE they hold.
// Lead between the impact and a block, or a player, keeps the EMP out (#fusionfactions:emp_shielding).
// NeoForge's explosion event hears of every block before it is hit, so claim mods can keep the EMP out of protected land.
// Zones aren't saved: a restart ends them, but our own blocks remember that they are shut down (power.EnergyBuffer).
public final class EmpZone {
    private static final int SWEEP_TICKS = 10;
    // How often an EMP asks a block or an item for its FE: many give only so much at a time, and some never run out.
    public static final int MAX_DRAINS = 64;
    private static final int PULSE_PARTICLES = 400;
    // Dead blocks that crackle per sweep.
    private static final int SPARKING_BLOCKS = 12;
    // The sound carries this many blocks (16 per volume).
    private static final float SOUND_VOLUME = 16.0F;

    private final ServerLevel level;
    private final ServerExplosion pulse;
    private final Vec3 center;
    private final int radius;
    private final long end;
    // The blocks it has come across, and whether it reaches them.
    private final Map<BlockPos, Boolean> reached = new HashMap<>();

    private EmpZone(ServerLevel level, ServerExplosion pulse, Vec3 center, int radius, long end) {
        this.level = level;
        this.pulse = pulse;
        this.center = center;
        this.radius = radius;
        this.end = end;
    }

    // An EMP missile goes off at center. False if a mod didn't let it.
    static boolean pulse(ServerLevel level, DamageSource source, Vec3 center, int tier, @Nullable Entity missile, @Nullable Shooter shooter) {
        int radius = MissileConfig.empRadius(tier);
        ServerExplosion pulse = new ServerExplosion(level, missile, source, null, center, radius, false, Explosion.BlockInteraction.DESTROY);
        if (EventHooks.onExplosionStart(level, pulse)) {
            return false;
        }
        // From just above the surface it hit: that may be the lead that is to keep it out.
        EmpZone zone = new EmpZone(level, pulse, center.add(0.0, 0.01, 0.0), radius, level.getGameTime() + MissileConfig.empDisableTicks(tier));
        List<Entity> players = new ArrayList<>(level.getPlayers(player -> player.position().closerThan(center, radius)
                && !player.hasInfiniteMaterials() && !player.isSpectator() && (shooter == null || shooter.canHarm(player))
                && !zone.isShielded(player.getEyePosition())));
        zone.sweep(players);
        int share = MissileConfig.empGearDrainPercent(tier);
        for (Entity entity : players) {
            if (entity instanceof ServerPlayer player && drainGear(player, share)) {
                player.sendOverlayMessage(Component.translatable("fusionfactions.emp.gear_drained", share).withStyle(ChatFormatting.RED));
            }
        }
        if (!zone.isOver()) {
            level.getData(ModAttachments.EMP_ZONES).add(zone);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, center.x, center.y + 1.0, center.z, PULSE_PARTICLES, radius * 0.4, radius * 0.25,
                radius * 0.4, 0.3);
        level.sendParticles(ParticleTypes.END_ROD, true, true, center.x, center.y + 1.0, center.z, PULSE_PARTICLES / 4, radius * 0.3, radius * 0.2,
                radius * 0.3, 0.1);
        level.playSound(null, center.x, center.y, center.z, ModSounds.MISSILE_EMP.get(), SoundSource.BLOCKS, SOUND_VOLUME, 1.0F);
        return true;
    }

    // Every tick, for every level.
    static void tick(ServerLevel level) {
        List<EmpZone> zones = level.getExistingDataOrNull(ModAttachments.EMP_ZONES);
        if (zones == null || zones.isEmpty()) {
            return;
        }
        zones.removeIf(EmpZone::isOver);
        if (level.getGameTime() % SWEEP_TICKS == 0) {
            for (EmpZone zone : zones) {
                zone.sweep(new ArrayList<>());
            }
        }
    }

    public boolean isOver() {
        return this.level.getGameTime() >= this.end;
    }

    // The game time when it is over.
    public long end() {
        return this.end;
    }

    // Shuts down whatever is there now. Claim mods can take blocks out of the event's list, and entities out of `players`.
    private void sweep(List<Entity> players) {
        List<BlockEntity> found = this.findBlocks();
        Set<BlockPos> fresh = new HashSet<>();
        for (BlockEntity block : found) {
            if (this.reached.putIfAbsent(block.getBlockPos(), false) == null) {
                fresh.add(block.getBlockPos());
            }
        }
        List<BlockPos> allowed = new ArrayList<>(fresh);
        if (!fresh.isEmpty() || !players.isEmpty()) {
            EventHooks.onExplosionDetonate(this.level, this.pulse, players, allowed);
        }
        for (BlockPos pos : allowed) {
            this.reached.computeIfPresent(pos, (at, reached) -> !this.isShielded(Vec3.atCenterOf(at)));
        }
        List<BlockPos> dead = new ArrayList<>();
        for (BlockEntity block : found) {
            BlockPos pos = block.getBlockPos();
            if (this.reached.get(pos) && this.hit(block, fresh.contains(pos))) {
                dead.add(pos);
            }
        }
        for (int i = 0; i < SPARKING_BLOCKS && !dead.isEmpty(); i++) {
            Vec3 at = Vec3.atCenterOf(dead.remove(this.level.getRandom().nextInt(dead.size())));
            this.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 4, 0.4, 0.4, 0.4, 0.1);
        }
    }

    private List<BlockEntity> findBlocks() {
        List<BlockEntity> found = new ArrayList<>();
        BlockPos middle = BlockPos.containing(this.center);
        for (int x = SectionPos.blockToSectionCoord(middle.getX() - this.radius); x <= SectionPos.blockToSectionCoord(middle.getX() + this.radius); x++) {
            for (int z = SectionPos.blockToSectionCoord(middle.getZ() - this.radius); z <= SectionPos.blockToSectionCoord(middle.getZ() + this.radius); z++) {
                LevelChunk chunk = this.level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) {
                    for (BlockEntity block : chunk.getBlockEntities().values()) {
                        if (block.getBlockPos().distSqr(middle) <= this.radius * this.radius) {
                            found.add(block);
                        }
                    }
                }
            }
        }
        return found;
    }

    private boolean isShielded(Vec3 at) {
        return BlockGetter.traverseBlocks(this.center, at, this.level,
                (level, pos) -> level.getBlockState(pos).is(ModTags.EMP_SHIELDING) ? Boolean.TRUE : null, level -> Boolean.FALSE);
    }

    // Shuts a block down. first: the zone hasn't seen it before. False if it has nothing to do with energy.
    private boolean hit(BlockEntity block, boolean first) {
        if (block instanceof EmpTarget target) {
            target.energy().shutDown(this.end);
            return true;
        }
        if (MekanismEmp.isIts(block)) {
            return MekanismEmp.hit(block, this, first);
        }
        return GregTechEmp.isIts(block) ? GregTechEmp.hit(block, this, first) : first && drain(this.level, block.getBlockPos());
    }

    // Takes all FE out of another mod's block, from every side its energy handler is reachable from.
    private static boolean drain(ServerLevel level, BlockPos pos) {
        boolean usesEnergy = false;
        for (int i = -1; i < Direction.values().length; i++) {
            Direction side = i < 0 ? null : Direction.values()[i];
            EnergyHandler handler = level.getCapability(Capabilities.Energy.BLOCK, pos, side);
            if (handler != null) {
                usesEnergy = true;
                extract(handler, Long.MAX_VALUE);
            }
        }
        return usesEnergy;
    }

    // Takes a share of the charge out of everything a player wears and carries. False if nothing had any.
    public static boolean drainGear(Player player, int percent) {
        boolean drained = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            // Our own items give no FE away.
            Integer charge = stack.get(ModDataComponents.ENERGY.get());
            if (charge != null) {
                stack.set(ModDataComponents.ENERGY.get(), charge - (int) share(charge, percent));
                drained |= charge > 0;
                continue;
            }
            if (GregTechEmp.drain(stack, percent)) {
                drained = true;
                continue;
            }
            EnergyHandler handler = ItemAccess.forPlayerSlot(player, slot).getCapability(Capabilities.Energy.ITEM);
            if (handler != null) {
                drained |= extract(handler, share(handler.getAmountAsLong(), percent)) > 0;
            }
        }
        return drained;
    }

    // Without multiplying first: some charges are close to the largest number there is.
    public static long share(long amount, int percent) {
        return amount / 100L * percent + amount % 100L * percent / 100L;
    }

    private static long extract(EnergyHandler handler, long amount) {
        long extracted = 0;
        for (int i = 0; i < MAX_DRAINS && extracted < amount; i++) {
            long before = handler.getAmountAsLong();
            try (Transaction transaction = Transaction.openRoot()) {
                extracted += MekanismEmp.extract(handler, (int) Math.min(amount - extracted, Integer.MAX_VALUE), transaction);
                transaction.commit();
            }
            if (handler.getAmountAsLong() >= before) {
                break;
            }
        }
        return extracted;
    }
}
