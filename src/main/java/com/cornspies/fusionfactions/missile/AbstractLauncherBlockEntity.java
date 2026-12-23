package com.cornspies.fusionfactions.missile;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.MissileConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;

// What the missile launcher and the silo controller share (D55): missile slots and a designator slot, an FE
// buffer, and the checks before a launch. Anyone can use them (D58). Every launch is checked here, on the server
// (§3.2): see status(). Subclasses say how many missiles they hold, which tiers they fire, where the missile starts, and
// their cooldown.
public abstract class AbstractLauncherBlockEntity extends BaseContainerBlockEntity implements EmpTarget {
    // The first missile slot and the designator's slot; a silo's other missile slots follow (so silos from before the
    // magazine keep their items where they were).
    public static final int MISSILE_SLOT = 0;
    public static final int DESIGNATOR_SLOT = 1;
    // Mods' cables can push up to this much FE per tick.
    private static final int ENERGY_MAX_INSERT = 10_000;
    private static final int SMOKE_DIRECTIONS = 24;
    // Data slots for the menu: status check, its value, stored energy in per mille.
    public static final int DATA_COUNT = 3;

    // Missile slots, in launch order.
    private final int[] missileSlots;
    private NonNullList<ItemStack> items;
    private final SimpleEnergyHandler energy;
    // Game time from which the launcher can fire again, and until which an EMP keeps it shut down.
    private long cooldownUntil;
    private long disabledUntil;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> AbstractLauncherBlockEntity.this.cachedStatus().check().ordinal();
                case 1 -> AbstractLauncherBlockEntity.this.cachedStatus().syncedValue();
                default -> (int) (1000L * AbstractLauncherBlockEntity.this.energy.getAmountAsLong()
                        / AbstractLauncherBlockEntity.this.energy.getCapacityAsLong());
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    // Where a launch starts, and the block above which the sky must be open. launchPos is null while the
    // launcher can't fire at all (an incomplete silo), with the number of missing blocks.
    protected record LaunchSite(@Nullable BlockPos launchPos, BlockPos skyPos, int missingBlocks) {
    }

    protected AbstractLauncherBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int missiles, int energyCapacity) {
        super(type, pos, state);
        this.missileSlots = missileSlots(missiles);
        this.items = NonNullList.withSize(missiles + 1, ItemStack.EMPTY);
        this.energy = new SimpleEnergyHandler(energyCapacity, ENERGY_MAX_INSERT, 0) {
            @Override
            protected void onEnergyChanged(int previousAmount) {
                AbstractLauncherBlockEntity.this.setChanged();
            }
        };
    }

    // The slots of a magazine for that many missiles, in launch order.
    static int[] missileSlots(int missiles) {
        int[] slots = new int[missiles];
        for (int i = 1; i < missiles; i++) {
            slots[i] = DESIGNATOR_SLOT + i;
        }
        return slots;
    }

    // The highest missile tier this launcher fires.
    protected abstract int maxTier();

    protected abstract int cooldownTicks();

    protected abstract LaunchSite site(ServerLevel level);

    // Called after a missile left.
    protected void onLaunch(ServerLevel level, LaunchSite site, @Nullable Shooter shooter) {
    }

    // The position the screen measures the distance to the target from.
    public BlockPos menuPos() {
        if (this.level instanceof ServerLevel level) {
            BlockPos launchPos = this.site(level).launchPos();
            if (launchPos != null) {
                return launchPos;
            }
        }
        return this.worldPosition;
    }

    // The menu asks for the status every tick; compute it once per tick at most.
    private LaunchStatus cachedStatus = LaunchStatus.READY;
    private long cachedStatusTime = Long.MIN_VALUE;

    private LaunchStatus cachedStatus() {
        if (this.level instanceof ServerLevel level && level.getGameTime() != this.cachedStatusTime) {
            this.cachedStatus = this.status(level);
            this.cachedStatusTime = level.getGameTime();
        }
        return this.cachedStatus;
    }

    public EnergyHandler energy() {
        return this.energy;
    }

    // The missiles the launch button fires, in order: one from each slot of the magazine, from the given one on.
    protected List<MissileItem> missiles(int from) {
        List<MissileItem> missiles = new ArrayList<>();
        for (int i = from; i < this.missileSlots.length; i++) {
            if (this.items.get(this.missileSlots[i]).getItem() instanceof MissileItem missile) {
                missiles.add(missile);
            }
        }
        return missiles;
    }

    public LaunchStatus status(ServerLevel level) {
        return this.check(level, true, 0);
    }

    // Everything the server checks before a launch, in the order a player would fix it. starting: before the first
    // missile; the rest of a salvo doesn't wait for the cooldown or a raid window. from: the slot of the magazine it goes
    // on with.
    protected LaunchStatus check(ServerLevel level, boolean starting, int from) {
        List<MissileItem> missiles = this.missiles(from);
        if (missiles.isEmpty()) {
            return LaunchStatus.of(LaunchStatus.Check.NO_MISSILE);
        }
        // No sky light, so no open sky either: the Nether.
        if (!level.dimensionType().hasSkyLight()) {
            return LaunchStatus.of(LaunchStatus.Check.WRONG_DIMENSION);
        }
        int range = Integer.MAX_VALUE;
        long cost = 0;
        for (MissileItem missile : missiles) {
            if (missile.tier() > this.maxTier()) {
                return LaunchStatus.of(LaunchStatus.Check.NEEDS_SILO);
            }
            range = Math.min(range, MissileConfig.range(missile.tier()));
            cost += MissileConfig.launchEnergy(missile.tier());
        }
        LaunchSite site = this.site(level);
        if (site.launchPos() == null) {
            return new LaunchStatus(LaunchStatus.Check.SILO_INCOMPLETE, site.missingBlocks());
        }
        GlobalPos target = this.target();
        if (target == null) {
            return LaunchStatus.of(LaunchStatus.Check.NO_TARGET);
        }
        if (!target.dimension().equals(level.dimension())) {
            return LaunchStatus.of(LaunchStatus.Check.OTHER_DIMENSION);
        }
        int distance = (int) MissileFlight.horizontalDistance(site.launchPos(), target.pos());
        if (distance < MissileConfig.minRange()) {
            return new LaunchStatus(LaunchStatus.Check.TOO_CLOSE, MissileConfig.minRange());
        }
        if (distance > range) {
            return new LaunchStatus(LaunchStatus.Check.TOO_FAR, range);
        }
        if (!level.canSeeSky(site.skyPos())) {
            return LaunchStatus.of(LaunchStatus.Check.SKY_BLOCKED);
        }
        long disabled = EmpTarget.remaining(this.disabledUntil, level.getGameTime());
        if (disabled > 0) {
            return new LaunchStatus(LaunchStatus.Check.DISABLED, (int) ((disabled + 19) / 20));
        }
        if (starting) {
            long cooldown = EmpTarget.remaining(this.cooldownUntil, level.getGameTime(), this.cooldownTicks());
            if (cooldown > 0) {
                return new LaunchStatus(LaunchStatus.Check.COOLDOWN, (int) ((cooldown + 19) / 20));
            }
            Optional<Duration> untilOpen = RaidWindows.untilOpen(RaidWindows.configured(), RaidWindows.now());
            if (untilOpen.isPresent()) {
                // 0 if none ever opens.
                return new LaunchStatus(LaunchStatus.Check.RAID_WINDOW_CLOSED, (int) ((untilOpen.get().toSeconds() + 59) / 60));
            }
        }
        // A full buffer is always enough to start, however expensive the config makes launches. After that, only the next
        // missile has to be paid for.
        long energyNeeded = Math.min(starting ? cost : MissileConfig.launchEnergy(missiles.getFirst().tier()), this.energy.getCapacityAsLong());
        if (MissileConfig.requirePower() && this.energy.getAmountAsLong() < energyNeeded) {
            return new LaunchStatus(LaunchStatus.Check.NO_POWER, (int) Math.ceilDiv(energyNeeded, 1000L));
        }
        return LaunchStatus.READY;
    }

    // A freshly placed launcher waits like after a launch (D86): breaking and placing it again is no way around the wait.
    // Not for players in creative mode.
    void placed(Level level, @Nullable LivingEntity placer) {
        if (placer == null || !placer.hasInfiniteMaterials()) {
            this.cooldownUntil = level.getGameTime() + this.cooldownTicks();
            this.setChanged();
        }
    }

    // The launch button. Returns the reason if it can't fire.
    public LaunchStatus launch(ServerLevel level, @Nullable ServerPlayer player) {
        LaunchStatus status = this.status(level);
        if (status.isReady()) {
            this.fire(level, Shooter.of(player), 0);
        }
        return status;
    }

    // Launches the first missile, looking from the given slot of the magazine on. The caller has checked that it can
    // (check). Returns the slot after it.
    protected int fire(ServerLevel level, @Nullable Shooter shooter, int from) {
        for (int i = from; i < this.missileSlots.length; i++) {
            ItemStack stack = this.items.get(this.missileSlots[i]);
            if (stack.getItem() instanceof MissileItem missile) {
                if (MissileConfig.requirePower()) {
                    this.energy.set(Math.max(0, this.energy.getAmountAsInt() - MissileConfig.launchEnergy(missile.tier())));
                }
                stack.shrink(1);
                this.cooldownUntil = level.getGameTime() + this.cooldownTicks();
                this.setChanged();
                LaunchSite site = this.site(level);
                MissileManager.launch(level, missile.type(), missile.tier(), site.launchPos(), this.target().pos(), shooter);
                launchSmoke(level, Vec3.atBottomCenterOf(site.skyPos()));
                this.onLaunch(level, site, shooter);
                return i + 1;
            }
        }
        return this.missileSlots.length;
    }

    // Smoke and fire blown out over the ground around the launcher or the hatch.
    private static void launchSmoke(ServerLevel level, Vec3 at) {
        for (int i = 0; i < SMOKE_DIRECTIONS; i++) {
            double angle = 2.0 * Math.PI * i / SMOKE_DIRECTIONS;
            // A count of 0 sends one particle with this direction and speed.
            level.sendParticles(ParticleTypes.CLOUD, true, true, at.x, at.y + 0.15, at.z, 0, Math.cos(angle), 0.04, Math.sin(angle), 0.45);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x, at.y + 0.2, at.z, 0, Math.cos(angle), 0.3, Math.sin(angle), 0.08);
        }
        level.sendParticles(ParticleTypes.FLAME, true, true, at.x, at.y + 0.3, at.z, 40, 0.3, 0.3, 0.3, 0.12);
        level.sendParticles(ParticleTypes.LAVA, true, true, at.x, at.y + 0.2, at.z, 10, 0.3, 0.1, 0.3, 0.0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x, at.y + 0.3, at.z, 25, 0.7, 0.3, 0.7, 0.02);
    }

    private @Nullable GlobalPos target() {
        return TargetDesignatorItem.target(this.items.get(DESIGNATOR_SLOT));
    }

    // An EMP drains the buffer and shuts the launcher down for a while.
    @Override
    public void empHit(long disabledUntil) {
        this.energy.set(0);
        this.disabledUntil = EmpTarget.extend(this.disabledUntil, disabledUntil, this.level.getGameTime());
        this.setChanged();
    }

    public ContainerData data() {
        return this.data;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == DESIGNATOR_SLOT ? stack.getItem() instanceof TargetDesignatorItem : stack.getItem() instanceof MissileItem;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, this.items);
        this.energy.serialize(output.child("Energy"));
        output.putLong("CooldownUntil", this.cooldownUntil);
        output.putLong("DisabledUntil", this.disabledUntil);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, this.items);
        input.child("Energy").ifPresent(this.energy::deserialize);
        this.cooldownUntil = input.getLongOr("CooldownUntil", 0L);
        this.disabledUntil = input.getLongOr("DisabledUntil", 0L);
    }

    @Override
    public int getContainerSize() {
        return this.missileSlots.length + 1;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new MissileLauncherMenu(this.layout(), containerId, inventory, this, this.data,
                ContainerLevelAccess.create(this.level, this.worldPosition), this.menuPos());
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(this.menuPos());
    }

    protected abstract MissileLauncherMenu.Layout layout();
}
