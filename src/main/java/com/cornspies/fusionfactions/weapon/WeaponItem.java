package com.cornspies.fusionfactions.weapon;

import java.util.function.Consumer;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.config.RocketConfig;
import com.cornspies.fusionfactions.config.WeaponConfig;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.weapon.upgrade.UpgradeItem;
import com.cornspies.fusionfactions.weapon.upgrade.UpgradeRules;
import com.cornspies.fusionfactions.weapon.upgrade.UpgradeType;
import com.cornspies.fusionfactions.weapon.upgrade.WeaponUpgrades;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

// A gun (DESIGN.md §4.2). The attack button is the trigger (D37, see Trigger): the first shot when it's
// pulled, then, for automatic weapons, one per fire interval while it's held. The use button aims down
// sights (D38), through vanilla's item-use flow, so the server knows who is aiming. Everything that
// matters runs on the server; the client only adds cosmetic effects (see client.WeaponClientEffects).
public class WeaponItem extends Item {
    // Ticks to raise the weapon to the eye.
    public static final int AIM_TICKS = 4;
    private static final int EMPTY_CLICK_TICKS = 10;
    private static final int MAX_RELOAD_GAP_TICKS = 2;
    private static final int BAR_COLOR = 0x55FFFF;
    private static final int BAR_COLOR_RELOADING = 0xFFAA00;

    // The rounds a new weapon holds (its default ammo component): more than any magazine, so it counts as a full
    // magazine of whatever size the server's config gives the weapon (see getAmmo) until it is first fired or reloaded.
    public static final int FULL_MAGAZINE = Integer.MAX_VALUE;

    private final WeaponStats defaultStats;

    public WeaponItem(WeaponStats defaultStats, Item.Properties properties) {
        super(properties);
        this.defaultStats = defaultStats;
    }

    // The weapon's stats in Weapons, before the server's config.
    public WeaponStats defaultStats() {
        return this.defaultStats;
    }

    // The weapon's own stats, without upgrades: as the server's config sets them ([weapons.<weapon>], WeaponConfig).
    public WeaponStats baseStats() {
        return WeaponConfig.stats(this, this.defaultStats);
    }

    // The stats of this weapon stack, with its installed upgrade parts (DESIGN.md §4.5).
    public WeaponStats stats(ItemStack stack) {
        return UpgradeRules.apply(this, this.baseStats(), WeaponUpgrades.of(stack));
    }

    // Rounds in the magazine, never more than it holds: a new weapon's FULL_MAGAZINE, or rounds left over after the
    // config made the magazine smaller, count as a full magazine.
    public static int getAmmo(ItemStack stack) {
        int rounds = stack.getOrDefault(ModDataComponents.AMMO.get(), 0);
        return stack.getItem() instanceof WeaponItem weapon ? Math.min(rounds, weapon.stats(stack).magazineSize()) : rounds;
    }

    public static boolean isReloading(ItemStack stack) {
        return stack.has(ModDataComponents.RELOAD.get());
    }

    // Aiming down sights: held as long as the use button is (D38).
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    // Whether the player aims with this weapon in the main hand. Compares the item, not the stack object:
    // every shot or loaded round replaces the client's copy of the stack, and vanilla keeps the item in
    // use when the item type stays the same.
    public static boolean isAiming(Player player, ItemStack stack) {
        return player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND && player.getMainHandItem().is(stack.getItem());
    }

    // Guns don't fire while the off hand is in use: behind a raised shield, or while eating.
    public static boolean isOffHandBusy(Player player) {
        return player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND;
    }

    // Whether the player aims and the weapon is up at the eye. One tick early, for the way to the server.
    private static boolean isRaised(Player player, ItemStack stack) {
        return isAiming(player, stack) && player.getTicksUsingItem() >= AIM_TICKS - 1;
    }

    // Maximum deviation of a pellet in degrees: less when aiming down sights (D39), once the weapon is raised.
    public static float spread(Player player, ItemStack stack, WeaponStats stats) {
        return stats.spreadDegrees() * (isRaised(player, stack) ? stats.aimSpreadFactor() : 1.0F);
    }

    // Whether the trigger asks for a shot now: pulled, or held on an automatic weapon. A weapon that isn't automatic but
    // spins up fires once it has. Also used by the shooter's client, to show the shot right away.
    public static boolean wantsShot(WeaponStats stats, boolean pulled, int heldTicks) {
        return pulled || stats.automatic() || stats.spinUpTicks() > 0 && heldTicks == stats.spinUpTicks();
    }

    // Called by Trigger every tick while the trigger is held, or a pull still counts. Returns whether the shot has to
    // wait for the fire interval.
    boolean triggerTick(ServerLevel level, Player player, ItemStack stack, Trigger.State trigger) {
        WeaponStats stats = this.stats(stack);
        boolean pulled = trigger.pullTicks > 0;
        return !isOffHandBusy(player) && wantsShot(stats, pulled, trigger.heldTicks) && this.tryFire(level, player, stack, stats, trigger, pulled);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    // pulled: the trigger was just pulled, as opposed to being held down. Returns whether the shot has to wait.
    private boolean tryFire(ServerLevel level, Player player, ItemStack stack, WeaponStats stats, Trigger.State trigger, boolean pulled) {
        long now = level.getGameTime();
        Long nextShot = stack.get(ModDataComponents.NEXT_SHOT.get());
        // A value further away than one interval is stale (e.g. from another world) and is ignored.
        if (nextShot != null && nextShot > now && nextShot - now <= stats.fireIntervalTicks() || trigger.cooldowns.isWaiting(this, now)) {
            return true;
        }
        // Holding the trigger doesn't interrupt a reload; pulling it again does.
        if (isReloading(stack) && !pulled) {
            return false;
        }
        if (trigger.heldTicks < stats.spinUpTicks()) {
            // Still spinning up. Pulling the trigger already stops a reload, so holding it doesn't resume one.
            stack.remove(ModDataComponents.RELOAD.get());
            return false;
        }
        int ammo = getAmmo(stack);
        if (ammo <= 0) {
            // Spare ammo is loaded right away. Without any, a held trigger clicks only now and then.
            boolean tell = pulled || trigger.heldTicks % EMPTY_CLICK_TICKS == 0;
            boolean reloading = player instanceof ServerPlayer serverPlayer && startReload(serverPlayer, tell);
            if (tell || reloading) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.WEAPON_EMPTY.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            return false;
        }

        stack.set(ModDataComponents.NEXT_SHOT.get(), now + stats.fireIntervalTicks());
        trigger.cooldowns.fired(this, now, stats.fireIntervalTicks());
        // Firing interrupts a reload. The rounds loaded so far stay in the magazine.
        stack.remove(ModDataComponents.RELOAD.get());
        stack.set(ModDataComponents.AMMO.get(), ammo - 1);
        this.shoot(level, player, stack, stats, pulled && trigger.pullAim != null ? trigger.pullAim : Trigger.Aim.of(player));
        // Everyone in hearing range but the shooter hears this. The shooter's client plays it right away (D22).
        GunshotPayload.broadcast(level, player instanceof ServerPlayer serverPlayer ? serverPlayer : null, player.position(), stats);
        return false;
    }

    // One shot, after the round has been taken from the magazine: the bullets (pellets) with spread.
    protected void shoot(ServerLevel level, Player player, ItemStack stack, WeaponStats stats, Trigger.Aim aim) {
        float spread = spread(player, stack, stats);
        for (int i = 0; i < stats.pellets(); i++) {
            spawnBullet(level, player, stats, aim, spread);
        }
    }

    private static void spawnBullet(ServerLevel level, Player player, WeaponStats stats, Trigger.Aim aim, float spread) {
        RandomSource random = player.getRandom();
        float pitch = aim.pitch() + (random.nextFloat() * 2.0F - 1.0F) * spread;
        float yaw = aim.yaw() + (random.nextFloat() * 2.0F - 1.0F) * spread;
        BulletEntity bullet = new BulletEntity(level, player, stats);
        bullet.shootFromRotation(player, pitch, yaw, 0.0F, stats.bulletSpeed(), 0.0F);
        level.addFreshEntity(bullet);
    }

    // Reload key (ReloadPayload). The client only says "reload"; everything is checked here.
    public static void tryStartReload(ServerPlayer player) {
        startReload(player, true);
    }

    // tell: say so if there is nothing to load.
    private static boolean startReload(ServerPlayer player, boolean tell) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof WeaponItem weapon) || isReloading(stack)) {
            return false;
        }
        WeaponStats stats = weapon.stats(stack);
        if (getAmmo(stack) >= stats.magazineSize()) {
            return false;
        }
        if (!player.hasInfiniteMaterials() && weapon.countAmmo(player) < stats.ammoPerRound()) {
            if (tell) {
                player.sendOverlayMessage(Component.translatable("fusionfactions.weapon.no_ammo", Component.translatable(weapon.ammoItem().getDescriptionId())));
            }
            return false;
        }
        stack.set(ModDataComponents.RELOAD.get(), player.level().getGameTime() + stats.reloadTicksPerRound());
        return true;
    }

    // Loads one round per interval while the weapon stays selected. Partial reloads are kept.
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        Long nextRound = stack.get(ModDataComponents.RELOAD.get());
        if (nextRound == null) {
            return;
        }
        if (slot != EquipmentSlot.MAINHAND || !(owner instanceof Player player)) {
            // Switching to another item cancels the reload.
            stack.remove(ModDataComponents.RELOAD.get());
            return;
        }
        WeaponStats stats = this.stats(stack);
        long now = level.getGameTime();
        if (now < nextRound && nextRound - now <= stats.reloadTicksPerRound()) {
            return;
        }
        // The weapon was somewhere else meanwhile (a chest, or its owner was offline), where nobody reloads it.
        if (now > nextRound + MAX_RELOAD_GAP_TICKS) {
            stack.remove(ModDataComponents.RELOAD.get());
            return;
        }
        int ammo = getAmmo(stack);
        if (ammo >= stats.magazineSize() || (!player.hasInfiniteMaterials() && !this.consumeAmmo(player, stats.ammoPerRound()))) {
            stack.remove(ModDataComponents.RELOAD.get());
            return;
        }
        stack.set(ModDataComponents.AMMO.get(), ammo + 1);
        if (ammo + 1 >= stats.magazineSize()) {
            stack.remove(ModDataComponents.RELOAD.get());
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.WEAPON_RELOAD_DONE.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        } else {
            stack.set(ModDataComponents.RELOAD.get(), now + stats.reloadTicksPerRound());
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.WEAPON_RELOAD.get(), SoundSource.PLAYERS, 0.6F, 1.0F);
        }
    }

    // The item this weapon loads: the shared ammo (D20); the rocket launcher has its own (D65).
    public Item ammoItem() {
        return ModItems.AMMO.get();
    }

    public int countAmmo(Player player) {
        Item ammoItem = this.ammoItem();
        Inventory inventory = player.getInventory();
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(ammoItem)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private boolean consumeAmmo(Player player, int amount) {
        if (this.countAmmo(player) < amount) {
            return false;
        }
        Item ammoItem = this.ammoItem();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && amount > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(ammoItem)) {
                int taken = Math.min(amount, stack.getCount());
                stack.shrink(taken);
                amount -= taken;
            }
        }
        return true;
    }

    // Lists the installed upgrade parts (DESIGN.md §4.5).
    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        this.describeStats(this.stats(stack), builder);
        WeaponUpgrades upgrades = WeaponUpgrades.of(stack);
        for (UpgradeType type : UpgradeType.values()) {
            int tier = upgrades.tier(type);
            if (tier == 0) {
                continue;
            }
            Component name = Component.translatable(type.translationKey()).append(" ").append(UpgradeItem.tierName(tier));
            if (UpgradeRules.accepts(this, type)) {
                builder.accept(name.copy().withStyle(UpgradeItem.tierColor(tier))
                        .append(Component.literal(": ").append(UpgradeRules.describe(this.baseStats(), type, tier)).withStyle(ChatFormatting.GRAY)));
            } else {
                builder.accept(Component.translatable("tooltip.fusionfactions.weapon.upgrade_inactive", name).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }

    // What the weapon does with its parts, by this server's config (D102).
    private void describeStats(WeaponStats stats, Consumer<Component> builder) {
        String damage = number(stats.damage());
        Component rounds = Component.translatable("tooltip.fusionfactions.weapon.magazine", stats.magazineSize());
        if (stats.guided()) {
            builder.accept(Component.translatable("tooltip.fusionfactions.weapon.blast", damage).withStyle(ChatFormatting.GRAY));
            builder.accept(rounds.copy().append(", ").append(Component.translatable("tooltip.fusionfactions.weapon.lock_range",
                    Math.round(RocketConfig.lockRange() * stats.lockRangeFactor()))).withStyle(ChatFormatting.GRAY));
            return;
        }
        builder.accept((stats.pellets() == 1 ? Component.translatable("tooltip.fusionfactions.weapon.damage", damage)
                : Component.translatable("tooltip.fusionfactions.weapon.damage.pellets", stats.pellets(), damage)).append(", ")
                .append(Component.translatable("tooltip.fusionfactions.weapon.piercing", Math.round(stats.armorPiercing() * 100.0F))).withStyle(ChatFormatting.GRAY));
        builder.accept(rounds.copy().append(", ").append(Component.translatable("tooltip.fusionfactions.weapon.range",
                Math.round(stats.bulletSpeed() * stats.bulletLifetimeTicks()))).withStyle(ChatFormatting.GRAY));
    }

    // Without decimals that say nothing: 6, 3.5.
    private static String number(float value) {
        return value == Math.rint(value) ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }

    // The durability bar shows how full the magazine is.
    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int magazine = this.stats(stack).magazineSize();
        return Math.round(13.0F * Math.min(getAmmo(stack), magazine) / magazine);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return isReloading(stack) ? BAR_COLOR_RELOADING : BAR_COLOR;
    }
}
