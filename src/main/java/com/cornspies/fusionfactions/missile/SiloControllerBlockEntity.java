package com.cornspies.fusionfactions.missile;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Missile silo controller (D55, D79): fires a salvo of up to six missiles of any tier, tier III included, out of a
// complete silo (SiloStructure). The launch button starts a countdown: an alarm sounds, the doors open and steam rises;
// then the missiles leave one after another. Pressing it again during the countdown stops it. Missiles start at the
// bottom of the shaft and leave through the hatch, which needs open sky above it.
public class SiloControllerBlockEntity extends AbstractLauncherBlockEntity {
    public static final int MAGAZINE = 6;
    // Holds a salvo of the most expensive launches.
    private static final int ENERGY_CAPACITY = 1_200_000;
    // How often the controller looks at its silo, and how long the formation animation spends on each layer.
    private static final int CHECK_INTERVAL_TICKS = 10;
    private static final int LAYER_TICKS = 8;
    // Players this close see the countdown.
    private static final double COUNTDOWN_DISTANCE = 32.0;
    // A missile's exhaust burns whoever is in the shaft or above it.
    private static final float EXHAUST_DAMAGE = 10.0F;
    private static final float EXHAUST_BURN_SECONDS = 5.0F;
    // From the middle of the silo to the corners where steam comes out, in blocks.
    private static final double STEAM_OFFSET = 1.2;

    // The hatch of the silo this controller has formed, or null.
    private @Nullable BlockPos formedHatch;
    // While forming: the next layer to light up, counted down from the floor (DEPTH) to the hatch (0). -1 when idle.
    private int formingLayer = -1;
    private int formingTimer;
    // Whether a silo formed before the last restart has been checked for a look it didn't finish.
    private boolean lookChecked;
    // A launch under way, or null. Not saved: a restart stops it, and what hasn't left stays in the magazine.
    private @Nullable Launch launch;
    // How many missiles have left, for the hatch to notice (SiloHatchBlockEntity).
    private int launched;

    private static final class Launch {
        // Who pressed the button: the missiles are theirs.
        private final @Nullable UUID shooter;
        private boolean counting = true;
        // Ticks until the next missile leaves.
        private int timer;

        private Launch(@Nullable UUID shooter, int timer) {
            this.shooter = shooter;
            this.timer = timer;
        }
    }

    public SiloControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.SILO_CONTROLLER.get(), pos, state, MAGAZINE, ENERGY_CAPACITY);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SiloControllerBlockEntity controller) {
        if (level instanceof ServerLevel serverLevel) {
            controller.tick(serverLevel);
        }
    }

    @Nullable
    BlockPos formedHatch() {
        return this.formedHatch;
    }

    boolean isLaunching() {
        return this.launch != null;
    }

    private void tick(ServerLevel level) {
        this.tickLaunch(level);
        this.tickForming(level);
        if (this.formedHatch != null && level.getBlockEntity(this.formedHatch) instanceof SiloHatchBlockEntity hatch) {
            List<MissileItem> missiles = this.missiles();
            hatch.show(level, this.formingLayer >= 0 || missiles.isEmpty() ? null : missiles.getFirst(), this.launched);
        }
    }

    // --- launching ---

    // The launch button: starts the countdown, or stops it.
    @Override
    public LaunchStatus launch(ServerLevel level, @Nullable ServerPlayer player) {
        LaunchStatus status = this.status(level);
        if (status.isReady()) {
            this.launch = new Launch(player == null ? null : player.getUUID(), MissileConfig.siloCountdownTicks());
        } else if (status.check() == LaunchStatus.Check.COUNTDOWN) {
            this.abort(level, null);
        }
        return status;
    }

    @Override
    public LaunchStatus status(ServerLevel level) {
        if (this.launch == null) {
            LaunchStatus status = super.status(level);
            // Complete, but not noticed yet.
            return status.isReady() && this.formedHatch == null ? LaunchStatus.of(LaunchStatus.Check.SILO_INCOMPLETE) : status;
        }
        return this.launch.counting ? new LaunchStatus(LaunchStatus.Check.COUNTDOWN, (this.launch.timer + 19) / 20)
                : LaunchStatus.of(LaunchStatus.Check.LAUNCHING);
    }

    private void tickLaunch(ServerLevel level) {
        Launch launch = this.launch;
        if (launch == null) {
            return;
        }
        // A lot can go wrong meanwhile: a broken silo, an EMP, a stolen missile, a roof over the hatch ...
        LaunchStatus status = this.formedHatch == null ? LaunchStatus.of(LaunchStatus.Check.SILO_INCOMPLETE) : this.check(level, false);
        if (!status.isReady()) {
            this.abort(level, status);
            return;
        }
        SiloHatchBlock.open(level, this.formedHatch);
        if (launch.timer > 0) {
            if (launch.counting) {
                this.countDown(level, this.formedHatch, launch.timer);
            }
            launch.timer--;
            return;
        }
        launch.counting = false;
        launch.timer = MissileConfig.siloSalvoTicks() - 1;
        this.fire(level, launch.shooter == null ? null : level.getServer().getPlayerList().getPlayer(launch.shooter));
        if (this.missiles().isEmpty()) {
            this.launch = null;
        }
    }

    private void countDown(ServerLevel level, BlockPos hatch, int ticks) {
        Vec3 top = Vec3.atBottomCenterOf(hatch.above());
        if (ticks % 20 == 0) {
            level.playSound(null, hatch, ModSounds.SILO_ALARM.get(), SoundSource.BLOCKS, 4.0F, 1.0F);
            this.tell(level, Component.translatable("fusionfactions.silo.countdown", ticks / 20).withStyle(ChatFormatting.RED));
        }
        // Steam hisses out of the corners, leaving the view of the missile in the shaft free.
        if (ticks % 4 == 0) {
            for (int corner = 0; corner < 4; corner++) {
                double x = top.x + (corner % 2 == 0 ? STEAM_OFFSET : -STEAM_OFFSET);
                double z = top.z + (corner < 2 ? STEAM_OFFSET : -STEAM_OFFSET);
                // A count of 0 sends one particle with this direction and speed.
                level.sendParticles(ParticleTypes.CLOUD, true, true, x, top.y + 0.1, z, 0, 0.0, 1.0, 0.0, 0.25);
            }
        }
    }

    // Stops a launch. What hasn't left stays in the magazine.
    private void abort(ServerLevel level, @Nullable LaunchStatus reason) {
        this.launch = null;
        Component message = Component.translatable("fusionfactions.silo.aborted").withStyle(ChatFormatting.GOLD);
        this.tell(level, reason == null ? message : message.copy().append(" ").append(reason.message()));
    }

    // Shows a message to everyone near.
    private void tell(ServerLevel level, Component message) {
        Vec3 center = Vec3.atCenterOf(this.worldPosition);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) < COUNTDOWN_DISTANCE * COUNTDOWN_DISTANCE) {
                player.sendOverlayMessage(message);
            }
        }
    }

    @Override
    protected void onLaunch(ServerLevel level, LaunchSite site, @Nullable Entity shooter) {
        this.launched++;
        BlockPos floor = site.launchPos();
        AABB exhaust = new AABB(floor.getX(), floor.getY() + 1, floor.getZ(), floor.getX() + 1, floor.getY() + SiloStructure.DEPTH + 2, floor.getZ() + 1);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, exhaust)) {
            entity.igniteForSeconds(EXHAUST_BURN_SECONDS);
            entity.hurtServer(level, level.damageSources().source(ModDamageTypes.MISSILE, null, shooter), EXHAUST_DAMAGE);
        }
    }

    // --- the silo around it ---

    // Forms the silo once it's complete: layer by layer from the floor up, with sparks and rising tones, then
    // a beam of light out of the hatch. Turns it back to plain blocks as soon as it's no longer complete.
    private void tickForming(ServerLevel level) {
        if (this.formingLayer >= 0 && this.formedHatch != null) {
            if (--this.formingTimer <= 0) {
                this.formLayer(level, this.formedHatch);
            }
            return;
        }
        if (level.getGameTime() % CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        BlockPos hatch = SiloStructure.find(level, this.worldPosition).hatch();
        if (Objects.equals(hatch, this.formedHatch)) {
            if (hatch != null && !this.lookChecked) {
                for (int layer = 0; layer <= SiloStructure.DEPTH; layer++) {
                    SiloStructure.setFormed(level, hatch, layer, true);
                }
            }
            this.lookChecked = true;
            return;
        }
        if (this.formedHatch != null) {
            this.unform(level);
        }
        this.formedHatch = hatch;
        this.setChanged();
        if (hatch != null) {
            this.formingLayer = SiloStructure.DEPTH;
            this.formingTimer = LAYER_TICKS;
        }
    }

    private void formLayer(ServerLevel level, BlockPos hatch) {
        int layer = this.formingLayer;
        SiloStructure.setFormed(level, hatch, layer, true);
        BlockPos center = hatch.below(layer);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5, 40, 1.0, 0.4, 1.0, 0.05);
        level.playSound(null, center, ModSounds.SILO_FORM_LAYER.get(), SoundSource.BLOCKS, 1.0F, 0.6F + 0.25F * (SiloStructure.DEPTH - layer));
        this.formingLayer--;
        this.formingTimer = LAYER_TICKS;
        if (this.formingLayer < 0) {
            level.playSound(null, hatch, ModSounds.SILO_FORMED.get(), SoundSource.BLOCKS, 2.0F, 1.0F);
            for (int i = 0; i < 12; i++) {
                level.sendParticles(ParticleTypes.END_ROD, hatch.getX() + 0.5, hatch.getY() - SiloStructure.DEPTH + 1 + i * 0.6, hatch.getZ() + 0.5,
                        3, 0.15, 0.1, 0.15, 0.01);
            }
        }
    }

    private void unform(ServerLevel level) {
        if (this.formedHatch == null) {
            return;
        }
        if (level.getBlockEntity(this.formedHatch) instanceof SiloHatchBlockEntity hatch) {
            hatch.show(level, null, this.launched);
        }
        for (int layer = 0; layer <= SiloStructure.DEPTH; layer++) {
            SiloStructure.setFormed(level, this.formedHatch, layer, false);
        }
        level.playSound(null, this.formedHatch, ModSounds.SILO_UNFORMED.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        this.formedHatch = null;
        this.formingLayer = -1;
        this.setChanged();
    }

    // Breaking the controller turns the rest of its silo back to plain blocks.
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel level) {
            this.unform(level);
        }
    }

    // --- the rest ---

    // One missile per slot; a salvo is one from each.
    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("FormedHatch", BlockPos.CODEC, this.formedHatch);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.formedHatch = input.read("FormedHatch", BlockPos.CODEC).orElse(null);
    }

    @Override
    protected int maxTier() {
        return MissileType.MAX_TIER;
    }

    @Override
    protected int cooldownTicks() {
        return MissileConfig.siloCooldownTicks();
    }

    @Override
    protected LaunchSite site(ServerLevel level) {
        SiloStructure.Match match = SiloStructure.find(level, this.worldPosition);
        BlockPos hatch = match.hatch();
        if (hatch == null) {
            return new LaunchSite(null, this.worldPosition.above(), match.missing());
        }
        return new LaunchSite(hatch.below(SiloStructure.DEPTH), hatch.above(), 0);
    }

    @Override
    protected MissileLauncherMenu.Layout layout() {
        return MissileLauncherMenu.Layout.SILO;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container." + FusionFactions.MODID + ".missile_silo");
    }
}
