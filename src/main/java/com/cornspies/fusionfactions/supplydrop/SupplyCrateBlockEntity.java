package com.cornspies.fusionfactions.supplydrop;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// A 27-slot container. It opens once a team has held the area around it for a while (D99, CrateHold), then for anyone. Its loot
// table is rolled when the first player opens it.
// Removes itself once emptied, or when its despawn time is reached.
public class SupplyCrateBlockEntity extends RandomizableContainerBlockEntity implements WorldlyContainer {
    private static final int SIZE = 27;
    private static final int MARKER_INTERVAL_TICKS = 10;
    private static final int CHECK_INTERVAL_TICKS = 20;
    private static final int[] NO_SLOTS = {};
    private static final int HOLD_INTERVAL_TICKS = 5;
    // How far up and down the area to hold reaches.
    private static final double HOLD_HEIGHT = 4.0;
    // Players this close see how it stands, in a bar at the top of the screen.
    private static final double BAR_DISTANCE = 48.0;
    private static final int RING_INTERVAL_TICKS = 20;
    private static final int RING_COLOR = 0x4FD8FF;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    // Game time at which the crate removes itself. Stays at MAX_VALUE until a drop sets it.
    private long despawnAt = Long.MAX_VALUE;
    // Whether players can open it. The clock itself isn't saved: after a restart it starts anew.
    private boolean unlocked;
    private final CrateHold hold = new CrateHold();
    private @Nullable ServerBossEvent holdBar;

    public SupplyCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.SUPPLY_CRATE.get(), pos, state);
    }

    public void fill(CrateRarity rarity, long lootSeed, long despawnAt) {
        this.setLootTable(rarity.lootTable(), lootSeed);
        this.despawnAt = despawnAt;
        this.setChanged();
    }

    // The loot table is cleared when it's rolled, which happens when the first player opens the crate.
    public boolean isOpened() {
        return this.lootTable == null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SupplyCrateBlockEntity crate) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        long time = level.getGameTime();
        // A crate copied from another world has that world's time.
        long lifetime = ServerConfig.DESPAWN_MINUTES.getAsInt() * 60L * 20L;
        if (crate.despawnAt != Long.MAX_VALUE && crate.despawnAt - time > lifetime) {
            crate.despawnAt = time + lifetime;
            crate.setChanged();
        }
        if (crate.isHoldRequired() && time % HOLD_INTERVAL_TICKS == 0) {
            crate.tickHold(serverLevel, serverLevel.players());
        }
        if (!crate.isOpened() && time % MARKER_INTERVAL_TICKS == 0) {
            // Tall smoke column, visible from far away, until the crate is opened.
            serverLevel.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true,
                    pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 1, 0.15, 0.0, 0.15, 0.01);
        }
        if (time % CHECK_INTERVAL_TICKS == 0 && ((crate.isOpened() && crate.isEmpty()) || time >= crate.despawnAt)) {
            crate.vanish(serverLevel);
        }
    }

    // Whether the area around it still has to be held before anyone can open it.
    public boolean isHoldRequired() {
        return !this.unlocked && !this.isOpened() && ServerConfig.HOLD_SECONDS.getAsInt() > 0;
    }

    private void tickHold(ServerLevel level, List<ServerPlayer> players) {
        int needed = ServerConfig.HOLD_SECONDS.getAsInt() * 20;
        Set<String> sides = new HashSet<>();
        for (ServerPlayer player : players) {
            if (this.canHold(player)) {
                sides.add(side(player));
            }
        }
        if (this.hold.tick(sides, HOLD_INTERVAL_TICKS, needed)) {
            this.unlocked = true;
            this.setChanged();
            this.removeHoldBar();
            level.playSound(null, this.getBlockPos(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.0F, 1.2F);
            DropAnnouncer.secured(level, this.getBlockState().getValue(SupplyCrateBlock.RARITY), this.getBlockPos(), this.holderName(level));
            return;
        }
        this.updateHoldBar(level, players, needed);
        if (level.getGameTime() % RING_INTERVAL_TICKS == 0) {
            this.drawRing(level);
        }
    }

    private boolean canHold(ServerPlayer player) {
        Vec3 offset = player.position().subtract(Vec3.atBottomCenterOf(this.getBlockPos()));
        return player.isAlive() && !player.isSpectator() && !player.hasInfiniteMaterials()
                && offset.horizontalDistance() <= ServerConfig.HOLD_RADIUS.getAsInt() + 0.5 && Math.abs(offset.y) <= HOLD_HEIGHT;
    }

    // A team's name, or the player's own without one. Team names have no spaces.
    private static String side(ServerPlayer player) {
        PlayerTeam team = player.getTeam();
        return team == null ? "player " + player.getScoreboardName() : team.getName();
    }

    private Component holderName(ServerLevel level) {
        String holder = this.hold.holder();
        if (holder == null) {
            return Component.empty();
        }
        PlayerTeam team = level.getScoreboard().getPlayerTeam(holder);
        return team != null ? team.getFormattedDisplayName() : Component.literal(holder.replaceFirst("^player ", ""));
    }

    private void updateHoldBar(ServerLevel level, List<ServerPlayer> players, int needed) {
        if (this.holdBar == null) {
            this.holdBar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        }
        int secondsLeft = (needed - this.hold.ticks() + 19) / 20;
        boolean started = this.hold.ticks() > 0;
        this.holdBar.setName(switch (this.hold.state()) {
            case HELD -> Component.translatable("fusionfactions.drop.hold.held", this.holderName(level), secondsLeft);
            case CONTESTED -> Component.translatable("fusionfactions.drop.hold.contested");
            case EMPTY -> started ? Component.translatable("fusionfactions.drop.hold.left", this.holderName(level))
                    : Component.translatable("fusionfactions.drop.hold.empty", ServerConfig.HOLD_SECONDS.getAsInt());
        });
        this.holdBar.setColor(switch (this.hold.state()) {
            case HELD -> BossEvent.BossBarColor.GREEN;
            case CONTESTED -> BossEvent.BossBarColor.RED;
            case EMPTY -> BossEvent.BossBarColor.WHITE;
        });
        this.holdBar.setProgress(Math.clamp(this.hold.ticks() / (float) needed, 0.0F, 1.0F));
        Vec3 center = Vec3.atCenterOf(this.getBlockPos());
        for (ServerPlayer player : players) {
            if (player.connection != null && player.position().closerThan(center, BAR_DISTANCE)) {
                this.holdBar.addPlayer(player);
            }
        }
        for (ServerPlayer player : List.copyOf(this.holdBar.getPlayers())) {
            if (player.isRemoved() || player.level() != level || !player.position().closerThan(center, BAR_DISTANCE)) {
                this.holdBar.removePlayer(player);
            }
        }
    }

    private void removeHoldBar() {
        if (this.holdBar != null) {
            this.holdBar.removeAllPlayers();
            this.holdBar = null;
        }
    }

    // A ring of dust around the area to hold.
    private void drawRing(ServerLevel level) {
        double radius = ServerConfig.HOLD_RADIUS.getAsInt() + 0.5;
        Vec3 center = Vec3.atBottomCenterOf(this.getBlockPos());
        int points = Math.min(64, (int) Math.ceil(radius * 6.0));
        for (int i = 0; i < points; i++) {
            double angle = Math.TAU * i / points;
            level.sendParticles(new DustParticleOptions(RING_COLOR, 1.2F), center.x + Math.cos(angle) * radius, center.y + 0.3, center.z + Math.sin(angle) * radius,
                    1, 0.0, 0.1, 0.0, 0.0);
        }
    }

    // Creative players can look into every crate.
    @Override
    public boolean canOpen(Player player) {
        return (!this.isHoldRequired() || player.hasInfiniteMaterials()) && super.canOpen(player);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        this.removeHoldBar();
    }

    // Removes the crate without dropping anything.
    public void vanish(ServerLevel level) {
        BlockPos pos = this.getBlockPos();
        level.sendParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.02);
        level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.6F, 0.8F);
        level.removeBlock(pos, false);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        // Crates never spill their contents. Players empty them, or the contents vanish on despawn.
    }

    // Closed to hoppers: a crate is opened by hand (D13). A hopper would roll the loot, and so end the smoke column, just
    // by looking into it.
    @Override
    public int[] getSlotsForFace(Direction side) {
        return NO_SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    @Override
    public void startOpen(ContainerUser user) {
        if (!this.remove && this.level != null && !user.getLivingEntity().isSpectator()) {
            this.level.playSound(null, this.getBlockPos(), SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5F, 1.0F);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!this.trySaveLootTable(output)) {
            ContainerHelper.saveAllItems(output, this.items);
        }
        output.putLong("DespawnAt", this.despawnAt);
        output.putBoolean("Unlocked", this.unlocked);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        if (!this.tryLoadLootTable(input)) {
            ContainerHelper.loadAllItems(input, this.items);
        }
        this.despawnAt = input.getLongOr("DespawnAt", Long.MAX_VALUE);
        this.unlocked = input.getBooleanOr("Unlocked", false);
    }

    @Override
    public int getContainerSize() {
        return SIZE;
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
    protected Component getDefaultName() {
        return Component.translatable("container.fusionfactions.supply_crate", this.getBlockState().getValue(SupplyCrateBlock.RARITY).displayName());
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }
}
