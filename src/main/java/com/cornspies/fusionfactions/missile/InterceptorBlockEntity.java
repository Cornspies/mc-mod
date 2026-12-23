package com.cornspies.fusionfactions.missile;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.power.MachineBlockEntity;
import com.cornspies.fusionfactions.power.MachineMenu;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.registry.ModMenuTypes;
import com.cornspies.fusionfactions.registry.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

// Interceptor (D53, D66, D80, DESIGN.md §6.9, §6b.8): a turret with four launch tubes. It turns towards the closest
// missile coming down within its range that it can see, and fires bursts of rockets at it until enough are on their way
// to bring it down; rockets can miss. Every rocket uses one from its slot (hoppers can fill it) and FE, whatever
// requirePower says. Works for anyone (D58); right click opens its menu. Reports its kills to the team of the player who
// placed it.
public class InterceptorBlockEntity extends MachineBlockEntity {
    public static final int SLOT = 0;
    public static final int MAX_ROCKETS = 16;
    public static final int TUBES = 4;
    public static final int CAPACITY = 100_000;
    private static final int MAX_INSERT = 10_000;
    private static final int SEARCH_INTERVAL_TICKS = 2;
    private static final int SKY_INTERVAL_TICKS = 20;
    private static final int CALL_INTERVAL_TICKS = 60 * 20;
    // The head needs a moment to turn towards a missile before it fires.
    private static final int AIM_TICKS = 10;
    // The point the head turns around, above the middle of the block's bottom, and how far from it rockets appear.
    public static final double PIVOT_HEIGHT = 13.0 / 16.0;
    private static final double MUZZLE_DISTANCE = 0.6;
    // Client: how fast the head turns, in degrees per tick: after a missile, and looking around while there is none.
    private static final float TURN_SPEED = 20.0F;
    private static final float TILT_SPEED = 10.0F;
    private static final float IDLE_TURN_SPEED = 1.5F;
    private static final float IDLE_TILT_SPEED = 2.0F;
    // Client: how far the head tilts from straight up while it waits, and while it is off, in degrees.
    private static final float IDLE_TILT = 35.0F;
    private static final float OFF_TILT = 88.0F;
    public static final List<MachineMenu.SlotSpec> SLOTS = List.of(MachineMenu.SlotSpec.input(89, 35, stack -> stack.is(ModItems.INTERCEPTOR_ROCKET.get())));
    // Data slots: energy per mille, rockets in the slot, status, seconds left of an EMP shutdown or the start-up, loaded
    // tubes, missiles shot down.
    public static final int DATA_COUNT = 6;

    public enum Status {
        READY,
        RELOADING,
        NO_POWER,
        NO_ROCKETS,
        SKY_BLOCKED,
        DISABLED,
        STARTING
    }

    private final BlockOwner owner = new BlockOwner();
    // Loaded tubes, and the game time when the next one is. The rockets stay in the slot until they are fired.
    private int tubes;
    private long tubeTime;
    // Game time from which it may fire.
    private long shotTime;
    // Not saved: game time from which it may ask for help again.
    private long nextCall;
    // Game time from which a freshly placed interceptor works.
    private long startsAt;
    private int kills;
    private long now;
    private boolean skyChecked;
    private boolean skyBlocked;
    // Synced to clients, along with the tubes: the missile the head follows (its entity id, -1 for none), and whether the
    // interceptor works at all.
    private int targetId = -1;
    private boolean online;
    private int syncedTargetId = -1;
    private int syncedTubes;
    private boolean syncedOnline;
    // Client only: where the head points, in degrees: around the vertical axis, and down from straight up
    // (client.InterceptorRenderer).
    private float yaw;
    private float previousYaw;
    private float tilt = IDLE_TILT;
    private float previousTilt = IDLE_TILT;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            InterceptorBlockEntity interceptor = InterceptorBlockEntity.this;
            return switch (index) {
                case 0 -> interceptor.energy.perMille();
                case 1 -> interceptor.items.get(SLOT).getCount();
                case 2 -> interceptor.status().ordinal();
                case 3 -> (int) ((interceptor.pauseTicks() + 19) / 20);
                case 4 -> interceptor.tubes;
                default -> Math.min(interceptor.kills, Short.MAX_VALUE);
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

    public InterceptorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.INTERCEPTOR.get(), pos, state, 1, CAPACITY, MAX_INSERT, 0);
        this.yaw = this.previousYaw = Math.floorMod(pos.hashCode(), 360);
    }

    // The team of the player who placed it gets its reports. It needs a moment to start up (D86).
    void placed(Level level, @Nullable LivingEntity placer) {
        this.owner.set(placer);
        this.startsAt = level.getGameTime() + MissileConfig.startupTicks(placer);
        this.setChanged();
    }

    // Ticks until it is back after an EMP, or has started up.
    private long pauseTicks() {
        long disabled = this.energy.shutdownTicks();
        return disabled > 0 ? disabled : EmpTarget.remaining(this.startsAt, this.now, MissileConfig.startupTicks(null));
    }

    // Missiles wake the interceptors around their target (D78).
    @Override
    public void onLoad() {
        super.onLoad();
        AirDefenseData.add(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        AirDefenseData.remove(this);
    }

    @Override
    public void serverTick(ServerLevel level) {
        this.now = level.getGameTime();
        if (!this.skyChecked || this.now % SKY_INTERVAL_TICKS == 0) {
            this.skyChecked = true;
            this.skyBlocked = level.getHeight(Heightmap.Types.MOTION_BLOCKING, this.worldPosition) > this.worldPosition.getY() + 1;
        }
        if (!this.energy.isShutDown()) {
            this.loadTubes();
        }
        Status status = this.status();
        this.online = status == Status.READY || status == Status.RELOADING;
        if (this.now % SEARCH_INTERVAL_TICKS == 0) {
            MissileEntity target = this.online ? this.findTarget(level) : null;
            this.follow(level, target);
            if (target != null && status == Status.READY && this.now >= this.shotTime && target.needsInterception()) {
                this.fire(level, target);
            }
        }
        this.sync(level);
    }

    // Loads one tube after another while there are rockets for them.
    private void loadTubes() {
        int rockets = Math.min(TUBES, this.items.get(SLOT).getCount());
        if (this.tubes >= rockets) {
            this.tubes = rockets;
            this.tubeTime = this.now + MissileConfig.interceptorReloadTicks();
        } else if (this.now >= this.tubeTime) {
            this.tubes++;
            this.tubeTime = this.now + MissileConfig.interceptorReloadTicks();
            this.setChanged();
        }
    }

    // Turns the head towards a missile, which takes a moment, or lets it go.
    private void follow(ServerLevel level, @Nullable MissileEntity target) {
        int id = target == null ? -1 : target.getId();
        if (id == this.targetId) {
            return;
        }
        if (target != null) {
            this.shotTime = Math.max(this.shotTime, this.now + (this.targetId < 0 ? AIM_TICKS : AIM_TICKS / 2));
            if (this.targetId < 0) {
                level.playSound(null, this.worldPosition, ModSounds.INTERCEPTOR_AIM.get(), SoundSource.BLOCKS, 2.0F, 1.0F);
            }
        }
        this.targetId = id;
    }

    private void fire(ServerLevel level, MissileEntity target) {
        Vec3 direction = InterceptorRocketEntity.middle(target).subtract(this.pivot()).normalize();
        Vec3 muzzle = this.pivot().add(direction.scale(MUZZLE_DISTANCE));
        level.addFreshEntity(new InterceptorRocketEntity(level, muzzle, target, this.worldPosition, MissileConfig.interceptorRocketDamage(),
                MissileConfig.interceptorHitChance()));
        level.sendParticles(ParticleTypes.CLOUD, true, true, muzzle.x, muzzle.y, muzzle.z, 12, 0.15, 0.15, 0.15, 0.06);
        level.sendParticles(ParticleTypes.FLAME, true, true, muzzle.x, muzzle.y, muzzle.z, 8, 0.1, 0.1, 0.1, 0.04);
        level.playSound(null, this.worldPosition, ModSounds.INTERCEPTOR_LAUNCH.get(), SoundSource.BLOCKS, 4.0F, 1.0F);
        this.items.get(SLOT).shrink(1);
        this.energy.set(this.energy.getAmountAsInt() - MissileConfig.interceptorEnergy());
        this.tubes--;
        this.shotTime = this.now + MissileConfig.interceptorBurstTicks();
        this.setChanged();
    }

    private Vec3 pivot() {
        return Vec3.atBottomCenterOf(this.worldPosition).add(0.0, PIVOT_HEIGHT, 0.0);
    }

    // What keeps it from firing, most important first; READY if nothing does.
    public Status status() {
        if (this.energy.isShutDown()) {
            return Status.DISABLED;
        }
        if (this.skyBlocked) {
            return Status.SKY_BLOCKED;
        }
        if (this.energy.getAmountAsLong() < MissileConfig.interceptorEnergy()) {
            return Status.NO_POWER;
        }
        if (this.items.get(SLOT).isEmpty()) {
            return Status.NO_ROCKETS;
        }
        if (this.pauseTicks() > 0) {
            return Status.STARTING;
        }
        return this.tubes == 0 ? Status.RELOADING : Status.READY;
    }

    public static Status status(MachineMenu menu) {
        Status[] values = Status.values();
        return values[Math.floorMod(menu.data(2), values.length)];
    }

    // The closest missile on its way down in range and in sight: one that still needs fire if there is any, otherwise one
    // to keep an eye on.
    private @Nullable MissileEntity findTarget(ServerLevel level) {
        if (!MissileData.get(level.getServer()).isDescending(level)) {
            return null;
        }
        double range = MissileConfig.interceptorRange();
        // From just above the block, so its own shape isn't in the way.
        Vec3 eye = Vec3.atBottomCenterOf(this.worldPosition.above());
        MissileEntity best = null;
        boolean bestNeedsFire = false;
        double bestDistance = 0.0;
        for (MissileEntity missile : level.getEntitiesOfClass(MissileEntity.class, AABB.ofSize(eye, range * 2, range * 2, range * 2),
                MissileEntity::isPickable)) {
            Vec3 aim = InterceptorRocketEntity.middle(missile);
            double distance = aim.distanceToSqr(eye);
            boolean needsFire = missile.needsInterception();
            boolean better = best == null || needsFire != bestNeedsFire ? best == null || needsFire : distance < bestDistance;
            if (distance <= range * range && better && level.clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    CollisionContext.empty())).getType() == HitResult.Type.MISS) {
                best = missile;
                bestNeedsFire = needsFire;
                bestDistance = distance;
            }
        }
        return best;
    }

    BlockOwner owner() {
        return this.owner;
    }

    List<ServerPlayer> owners(MinecraftServer server) {
        return this.owner.online(server);
    }

    // Whether its owners should hear that it can't fire at a missile (D97), at most once a minute.
    boolean needsHelp(long now) {
        boolean stuck = switch (this.status()) {
            case NO_POWER, NO_ROCKETS, SKY_BLOCKED, DISABLED -> true;
            default -> false;
        };
        if (!stuck || now < this.nextCall) {
            return false;
        }
        this.nextCall = now + CALL_INTERVAL_TICKS;
        return true;
    }

    // One of its rockets brought a missile down.
    void onKill(ServerLevel level, Component missile) {
        this.kills++;
        this.setChanged();
        BlockPos pos = this.worldPosition;
        Component message = Component.translatable("fusionfactions.interceptor.prefix", pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.GOLD)
                .append(" ")
                .append(Component.translatable("fusionfactions.interceptor.kill", missile).withStyle(ChatFormatting.GREEN));
        for (ServerPlayer player : this.owner.online(level.getServer())) {
            player.sendSystemMessage(message);
        }
    }

    private void sync(ServerLevel level) {
        if (this.targetId != this.syncedTargetId || this.tubes != this.syncedTubes || this.online != this.syncedOnline) {
            this.syncedTargetId = this.targetId;
            this.syncedTubes = this.tubes;
            this.syncedOnline = this.online;
            level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Tubes", this.tubes);
        tag.putInt("Target", this.targetId);
        tag.putBoolean("Online", this.online);
        return tag;
    }

    // Turns the head: after its missile, slowly around while it waits for one, and hanging down while it doesn't work.
    public static void clientTick(Level level, BlockPos pos, BlockState state, InterceptorBlockEntity interceptor) {
        interceptor.previousYaw = interceptor.yaw;
        interceptor.previousTilt = interceptor.tilt;
        if (interceptor.online && interceptor.targetId >= 0 && level.getEntity(interceptor.targetId) instanceof MissileEntity missile) {
            Vec3 to = InterceptorRocketEntity.middle(missile).subtract(interceptor.pivot()).normalize();
            interceptor.yaw = Mth.approachDegrees(interceptor.yaw, (float) Math.toDegrees(Mth.atan2(to.x, to.z)), TURN_SPEED);
            interceptor.tilt = Mth.approach(interceptor.tilt, (float) Math.toDegrees(Math.acos(Math.clamp(to.y, -1.0, 1.0))), TILT_SPEED);
        } else if (interceptor.online) {
            interceptor.yaw = Mth.wrapDegrees(interceptor.yaw + IDLE_TURN_SPEED);
            interceptor.tilt = Mth.approach(interceptor.tilt, IDLE_TILT, IDLE_TILT_SPEED);
        } else {
            interceptor.tilt = Mth.approach(interceptor.tilt, OFF_TILT, IDLE_TILT_SPEED);
        }
    }

    public float yaw(float partialTicks) {
        return Mth.rotLerp(partialTicks, this.previousYaw, this.yaw);
    }

    public float tilt(float partialTicks) {
        return Mth.lerp(partialTicks, this.previousTilt, this.tilt);
    }

    public int tubes() {
        return this.tubes;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(ModItems.INTERCEPTOR_ROCKET.get());
    }

    @Override
    public int getMaxStackSize() {
        return MAX_ROCKETS;
    }

    // Hoppers fill it but can't empty it.
    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container." + FusionFactions.MODID + ".interceptor");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return menu(containerId, inventory, this, this.data, ContainerLevelAccess.create(this.level, this.worldPosition));
    }

    public static MachineMenu clientMenu(int containerId, Inventory inventory) {
        return menu(containerId, inventory, new SimpleContainer(SLOTS.size()), new SimpleContainerData(DATA_COUNT), ContainerLevelAccess.NULL);
    }

    private static MachineMenu menu(int containerId, Inventory inventory, Container container, ContainerData data, ContainerLevelAccess access) {
        return new MachineMenu(ModMenuTypes.INTERCEPTOR.get(), containerId, inventory, container, data, access, ModBlocks.INTERCEPTOR.get(), SLOTS);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        this.owner.save(output);
        output.putInt("Tubes", this.tubes);
        output.putInt("Kills", this.kills);
        output.putLong("StartsAt", this.startsAt);
    }

    // From disk, or on clients from getUpdateTag.
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.owner.load(input);
        this.tubes = Math.clamp(input.getIntOr("Tubes", 0), 0, TUBES);
        this.kills = input.getIntOr("Kills", 0);
        this.startsAt = input.getLongOr("StartsAt", 0L);
        this.targetId = input.getIntOr("Target", this.targetId);
        this.online = input.getBooleanOr("Online", this.online);
    }
}
