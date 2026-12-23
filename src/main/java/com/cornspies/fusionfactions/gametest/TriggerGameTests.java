package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.weapon.BulletEntity;
import com.cornspies.fusionfactions.weapon.ModDamageTypes;
import com.cornspies.fusionfactions.weapon.Trigger;
import com.cornspies.fusionfactions.weapon.WeaponItem;
import com.cornspies.fusionfactions.weapon.WeaponStats;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Trigger and aiming checks (D37–D39). Registered by WeaponGameTests. The shooters aim at the floor so
// no bullet leaves the test.
public final class TriggerGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("semi_auto_fires_once_per_pull", () -> TriggerGameTests::semiAutoFiresOncePerPull),
            TEST_FUNCTIONS.register("automatic_fires_while_held", () -> TriggerGameTests::automaticFiresWhileHeld),
            TEST_FUNCTIONS.register("aiming_reduces_spread", () -> TriggerGameTests::aimingReducesSpread),
            TEST_FUNCTIONS.register("quick_clicks_count", () -> TriggerGameTests::quickClicksCount),
            TEST_FUNCTIONS.register("pull_keeps_its_aim", () -> TriggerGameTests::pullKeepsItsAim),
            TEST_FUNCTIONS.register("switching_guns_is_no_faster", () -> TriggerGameTests::switchingGunsIsNoFaster),
            TEST_FUNCTIONS.register("busy_off_hand_stops_firing", () -> TriggerGameTests::busyOffHandStopsFiring),
            TEST_FUNCTIONS.register("bullets_wear_shields_down", () -> TriggerGameTests::bulletsWearShieldsDown));

    // Holding the trigger of a semi-automatic weapon fires once; pulling it again fires again.
    private static void semiAutoFiresOncePerPull(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.PISTOL.get());
        int magazine = ModItems.PISTOL.get().baseStats().magazineSize();
        Trigger.press(player);
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 1, "rounds after the first pull");
        helper.onEachTick(() -> Trigger.tick(player));
        helper.runAfterDelay(10, () -> {
            helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 1, "rounds after holding the trigger");
            Trigger.release(player);
            Trigger.press(player);
            Trigger.tick(player);
            helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 2, "rounds after the second pull");
            helper.succeed();
        });
    }

    // An automatic weapon keeps firing at its fire interval while the trigger is held, and stops on release.
    private static void automaticFiresWhileHeld(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.SMG.get());
        int magazine = WeaponItem.getAmmo(player.getMainHandItem());
        Trigger.press(player);
        helper.onEachTick(() -> Trigger.tick(player));
        helper.runAfterDelay(10, () -> {
            int fired = magazine - WeaponItem.getAmmo(player.getMainHandItem());
            // One shot every 2 ticks for 10 ticks.
            helper.assertTrue(fired >= 4 && fired <= 6, "the SMG should fire about 5 times in 10 ticks, not " + fired);
            Trigger.release(player);
            int left = WeaponItem.getAmmo(player.getMainHandItem());
            helper.runAfterDelay(6, () -> {
                helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), left, "rounds after releasing the trigger");
                helper.succeed();
            });
        });
    }

    // Aiming down sights halves the spread; the sniper is only accurate when scoped. Neither before the weapon is raised.
    private static void aimingReducesSpread(GameTestHelper helper) {
        for (Item item : List.of(ModItems.SMG.get(), ModItems.SNIPER_RIFLE.get())) {
            // Unlike a mock server player, this one can tick.
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(helper.absoluteVec(new Vec3(0.5, 1.0, 0.5)));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            ItemStack stack = player.getMainHandItem();
            WeaponStats stats = ((WeaponItem) item).stats(stack);
            helper.assertValueEqual(WeaponItem.spread(player, stack, stats), stats.spreadDegrees(), "hip-fire spread");
            player.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(WeaponItem.isAiming(player, stack), "using the weapon should count as aiming");
            helper.assertValueEqual(WeaponItem.spread(player, stack, stats), stats.spreadDegrees(), "spread while the weapon is being raised");
            for (int tick = 0; tick < WeaponItem.AIM_TICKS; tick++) {
                player.tick();
            }
            helper.assertValueEqual(WeaponItem.spread(player, stack, stats), stats.spreadDegrees() * stats.aimSpreadFactor(), "aimed spread");
        }
        helper.assertValueEqual(WeaponItem.spread(shooter(helper, ModItems.SNIPER_RIFLE.get()), new ItemStack(ModItems.SNIPER_RIFLE.get()),
                ModItems.SNIPER_RIFLE.get().baseStats()), 4.0F, "the sniper's hip-fire spread");
        helper.succeed();
    }

    // A click that is over before the server's next tick fires, and so does one that comes just before the gun is ready.
    private static void quickClicksCount(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.PISTOL.get());
        int magazine = ModItems.PISTOL.get().baseStats().magazineSize();
        int interval = ModItems.PISTOL.get().baseStats().fireIntervalTicks();
        click(player);
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 1, "rounds after a quick click");
        helper.onEachTick(() -> Trigger.tick(player));
        helper.runAfterDelay(interval - 2, () -> {
            click(player);
            helper.runAfterDelay(3, () -> {
                helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 2, "rounds after a click two ticks early");
                helper.runAfterDelay(interval * 3L, () -> {
                    helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 2, "rounds some time later");
                    helper.succeed();
                });
            });
        });
    }

    // The shot goes where the player looked when pulling the trigger, not where the recoil has moved the view since.
    private static void pullKeepsItsAim(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.PISTOL.get());
        Trigger.press(player);
        player.setXRot(-90.0F);
        Trigger.tick(player);
        List<BulletEntity> bullets = helper.getLevel().getEntitiesOfClass(BulletEntity.class, player.getBoundingBox().inflate(2.0),
                bullet -> bullet.getOwner() == player);
        helper.assertValueEqual(bullets.size(), 1, "bullets");
        helper.assertTrue(bullets.getFirst().getDeltaMovement().y < 0.0, "the bullet should fly down, where the player looked when clicking");
        helper.succeed();
    }

    // Several guns of a kind don't fire faster than one, and another gun has to wait a moment after a shot.
    private static void switchingGunsIsNoFaster(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.SHOTGUN.get());
        int interval = ModItems.SHOTGUN.get().baseStats().fireIntervalTicks();
        int magazine = ModItems.SHOTGUN.get().baseStats().magazineSize();
        ItemStack second = new ItemStack(ModItems.SHOTGUN.get());
        ItemStack pistol = new ItemStack(ModItems.PISTOL.get());
        click(player);
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 1, "rounds in the first shotgun");
        player.setItemInHand(InteractionHand.MAIN_HAND, pistol);
        click(player);
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(pistol), ModItems.PISTOL.get().baseStats().magazineSize(), "rounds in the pistol right after");
        player.setItemInHand(InteractionHand.MAIN_HAND, second);
        helper.runAfterDelay(interval - 1, () -> {
            Trigger.release(player);
            Trigger.press(player);
            Trigger.tick(player);
            helper.assertValueEqual(WeaponItem.getAmmo(second), magazine, "rounds in the second shotgun before the interval is over");
            helper.runAfterDelay(1, () -> {
                Trigger.tick(player);
                helper.assertValueEqual(WeaponItem.getAmmo(second), magazine - 1, "rounds in the second shotgun after the interval");
                helper.succeed();
            });
        });
    }

    // No shooting from behind a raised shield, or while eating.
    private static void busyOffHandStopsFiring(GameTestHelper helper) {
        Player player = shooter(helper, ModItems.SMG.get());
        int magazine = WeaponItem.getAmmo(player.getMainHandItem());
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        player.startUsingItem(InteractionHand.OFF_HAND);
        Trigger.press(player);
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine, "rounds while the shield is up");
        player.stopUsingItem();
        Trigger.tick(player);
        helper.assertValueEqual(WeaponItem.getAmmo(player.getMainHandItem()), magazine - 1, "rounds after lowering the shield");
        helper.succeed();
    }

    // Light bullets cost a shield 5 durability (D84), heavy ones what they do in vanilla. The one behind it isn't hurt.
    private static void bulletsWearShieldsDown(GameTestHelper helper) {
        // A mock server player has no connection and can't be hurt.
        Player target = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 position = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        target.snapTo(position.x, position.y, position.z, 0.0F, 0.0F);
        // New entities look in a random direction, and shields follow the head.
        target.setYHeadRot(0.0F);
        ItemStack shield = new ItemStack(Items.SHIELD);
        // Up at once.
        BlocksAttacks blocking = shield.get(DataComponents.BLOCKS_ATTACKS);
        shield.set(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(0.0F, blocking.disableCooldownScale(), blocking.damageReductions(), blocking.itemDamage(),
                blocking.bypassedBy(), blocking.blockSound(), blocking.disableSound()));
        target.setItemInHand(InteractionHand.MAIN_HAND, shield);
        target.startUsingItem(InteractionHand.MAIN_HAND);
        Player shooter = helper.makeMockServerPlayer(GameType.SURVIVAL);
        BulletEntity bullet = new BulletEntity(ModEntityTypes.BULLET.get(), helper.getLevel());
        bullet.setPos(position.add(0.0, 1.0, 2.0));
        DamageSource source = helper.getLevel().damageSources().source(ModDamageTypes.BULLET, bullet, shooter);
        int worn = 0;
        for (Map.Entry<WeaponItem, Integer> gun : Map.of(ModItems.GATLING_GUN.get(), 5, ModItems.SHOTGUN.get(), 5, ModItems.PISTOL.get(), 7,
                ModItems.SNIPER_RIFLE.get(), 19).entrySet()) {
            target.hurtServer(helper.getLevel(), source, gun.getKey().baseStats().damage());
            worn += gun.getValue();
            helper.assertValueEqual(target.getMainHandItem().getDamageValue(), worn, "wear after a bullet from " + gun.getKey());
        }
        helper.assertValueEqual(target.getHealth(), target.getMaxHealth(), "health behind the shield");
        helper.succeed();
    }

    private static void click(Player player) {
        Trigger.press(player);
        Trigger.release(player);
    }

    // A survival player above the test block, looking straight down.
    private static Player shooter(GameTestHelper helper, Item weapon) {
        Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        Vec3 position = helper.absoluteVec(new Vec3(0.5, 1.0, 0.5));
        player.snapTo(position.x, position.y, position.z, 0.0F, 90.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
        return player;
    }

    private TriggerGameTests() {
    }
}
