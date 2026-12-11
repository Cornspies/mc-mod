package com.cornspies.fusionfactions.gametest;

import java.util.List;
import java.util.function.Consumer;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.config.WeaponConfig;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.weapon.WeaponItem;
import com.cornspies.fusionfactions.weapon.WeaponStats;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Weapon stats in the synced config (D75). Registered by WeaponGameTests.
public final class WeaponConfigGameTests {
    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, FusionFactions.MODID);

    static final List<DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>>> TESTS = List.of(
            TEST_FUNCTIONS.register("weapon_config_defaults_match_table", () -> WeaponConfigGameTests::configDefaultsMatchTable),
            TEST_FUNCTIONS.register("weapon_config_changes_stats", () -> WeaponConfigGameTests::configChangesStats));

    // The config's default values give exactly the stats in Weapons: every setting reads back into the right stat, with
    // percentages and rounding undone, so an untouched config changes nothing.
    private static void configDefaultsMatchTable(GameTestHelper helper) {
        for (DeferredItem<WeaponItem> weapon : ModItems.WEAPONS) {
            WeaponItem item = weapon.get();
            helper.assertValueEqual(WeaponConfig.statsFromConfigDefaults(item, item.defaultStats()), item.defaultStats(),
                    weapon.getId().getPath() + " stats from the config defaults");
        }
        helper.succeed();
    }

    // Changed values take effect, and a new weapon comes with a full magazine of the configured size. Uses the auto
    // pistol, which no other test fires, and puts the values back before returning (no other test runs in between).
    private static void configChangesStats(GameTestHelper helper) {
        ModConfigSpec.IntValue magazine = ServerConfig.SPEC.getValues().get(List.of("weapons", "auto_pistol", "magazineSize"));
        ModConfigSpec.BooleanValue automatic = ServerConfig.SPEC.getValues().get(List.of("weapons", "auto_pistol", "automatic"));
        ModConfigSpec.DoubleValue piercing = ServerConfig.SPEC.getValues().get(List.of("weapons", "auto_pistol", "armorPiercingPercent"));
        int oldMagazine = magazine.get();
        boolean oldAutomatic = automatic.get();
        double oldPiercing = piercing.get();
        try {
            magazine.set(oldMagazine + 7);
            automatic.set(!oldAutomatic);
            piercing.set(75.0);
            WeaponStats stats = ModItems.AUTO_PISTOL.get().baseStats();
            helper.assertValueEqual(stats.magazineSize(), oldMagazine + 7, "magazine size");
            helper.assertValueEqual(stats.automatic(), !oldAutomatic, "fire mode");
            helper.assertValueEqual(stats.armorPiercing(), 0.75F, "armor piercing (75%)");
            helper.assertValueEqual(WeaponItem.getAmmo(new ItemStack(ModItems.AUTO_PISTOL.get())), oldMagazine + 7, "rounds in a new auto pistol");
        } finally {
            magazine.set(oldMagazine);
            automatic.set(oldAutomatic);
            piercing.set(oldPiercing);
        }
        helper.succeed();
    }

    private WeaponConfigGameTests() {
    }
}
