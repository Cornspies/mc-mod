package com.cornspies.fusionfactions.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import com.cornspies.fusionfactions.weapon.WeaponStats;
import com.cornspies.fusionfactions.weapon.Weapons;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.ModConfigSpec;

// Weapon stats (DESIGN.md §4.3, D75), part of the synced server config so admins can tune every weapon without a new
// build: one section per weapon, [weapons.<weapon>]. Clients get the same values when they join, for the ammo HUD,
// recoil and tooltips. The defaults are the table in weapon.Weapons; upgrade parts (UpgradeRules) apply on top.
public final class WeaponConfig {
    // The weapons in the config, in roster order, with their defaults. Keys are item names.
    private static final Map<String, WeaponStats> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("pistol", Weapons.PISTOL);
        DEFAULTS.put("auto_pistol", Weapons.AUTO_PISTOL);
        DEFAULTS.put("smg", Weapons.SMG);
        DEFAULTS.put("shotgun", Weapons.SHOTGUN);
        DEFAULTS.put("sniper_rifle", Weapons.SNIPER_RIFLE);
        DEFAULTS.put("gatling_gun", Weapons.GATLING_GUN);
        DEFAULTS.put("rocket_launcher", Weapons.ROCKET_LAUNCHER);
    }

    // Which weapons a setting is for: guns fire bullets, the rocket launcher fires guided rockets, and the sniper's scope
    // has its own zoom levels.
    private enum For {
        ALL(stats -> true),
        GUNS(stats -> !stats.guided()),
        ROCKETS(WeaponStats::guided),
        UNSCOPED(stats -> !stats.scoped());

        private final Predicate<WeaponStats> test;

        For(Predicate<WeaponStats> test) {
            this.test = test;
        }
    }

    private enum Kind {
        DECIMAL,
        WHOLE,
        // true / false, read as 1 / 0.
        SWITCH
    }

    // One setting in a weapon's section: its key, which weapons have it, its type and limits, how it maps to
    // WeaponStats, and its comment (shown in the file and as the tooltip in the config screen). Shares, 0 to 1 in
    // WeaponStats, are written as percentages (scale 100).
    private record Stat(String key, For applies, Kind kind, double min, double max, double scale, ToDoubleFunction<WeaponStats> get,
            BiConsumer<WeaponStats.Builder, Double> set, String comment) {

        static Stat decimal(String key, For applies, double min, double max, ToDoubleFunction<WeaponStats> get, BiConsumer<WeaponStats.Builder, Double> set,
                String comment) {
            return new Stat(key, applies, Kind.DECIMAL, min, max, 1.0, get, set, comment);
        }

        static Stat percent(String key, For applies, ToDoubleFunction<WeaponStats> get, BiConsumer<WeaponStats.Builder, Double> set, String comment) {
            return new Stat(key, applies, Kind.DECIMAL, 0.0, 100.0, 100.0, get, set, comment);
        }

        static Stat whole(String key, For applies, int min, int max, ToDoubleFunction<WeaponStats> get, BiConsumer<WeaponStats.Builder, Double> set,
                String comment) {
            return new Stat(key, applies, Kind.WHOLE, min, max, 1.0, get, set, comment);
        }

        ModConfigSpec.ConfigValue<?> define(ModConfigSpec.Builder builder, WeaponStats defaults) {
            double value = this.get.applyAsDouble(defaults) * this.scale;
            builder.comment(this.comment);
            return switch (this.kind) {
                case DECIMAL -> builder.defineInRange(this.key, clean(value), this.min, this.max);
                case WHOLE -> builder.defineInRange(this.key, (int) Math.round(value), (int) this.min, (int) this.max);
                case SWITCH -> builder.define(this.key, value != 0.0);
            };
        }

        void read(WeaponStats.Builder builder, Object value) {
            double number = value instanceof Boolean flag ? (flag ? 1.0 : 0.0) : ((Number) value).doubleValue() / this.scale;
            this.set.accept(builder, number);
        }

        // Floats as the short decimals they were written as (0.4F is 0.4000000059604645 as a double), so the file shows
        // 0.4 and reads back as the same float.
        private static double clean(double value) {
            return Math.round(value * 10_000.0) / 10_000.0;
        }
    }

    private static final List<Stat> STATS = List.of(
            Stat.decimal("damage", For.GUNS, 0.0, 1000.0, WeaponStats::damage, (b, v) -> b.damage(v.floatValue()),
                    "Damage of each pellet that hits, in health points (20 = a full health bar), before armor. Headshots do 1.5 times as much."),
            Stat.decimal("damage", For.ROCKETS, 0.0, 1000.0, WeaponStats::damage, (b, v) -> b.damage(v.floatValue()),
                    "Damage at the centre of a rocket's blast, in health points. It falls off to nothing at [rocketLauncher] blastRadius."),
            Stat.whole("pellets", For.GUNS, 1, 64, WeaponStats::pellets, (b, v) -> b.pellets(v.intValue()),
                    "Pellets per shot, each doing the full damage. The shotgun fires a spread of them."),
            Stat.whole("magazineSize", For.ALL, 1, 1000, WeaponStats::magazineSize, (b, v) -> b.magazine(v.intValue()),
                    "Rounds in a full magazine. The magazine upgrade adds to it."),
            Stat.whole("fireIntervalTicks", For.ALL, 1, 1200, WeaponStats::fireIntervalTicks, (b, v) -> b.fireInterval(v.intValue()),
                    "Ticks between two shots, at least (20 ticks = 1 second)."),
            new Stat("automatic", For.GUNS, Kind.SWITCH, 0.0, 1.0, 1.0, stats -> stats.automatic() ? 1.0 : 0.0, (b, v) -> b.automatic(v != 0.0),
                    "Keeps firing while the trigger is held. Otherwise it fires once per click."),
            Stat.whole("spinUpTicks", For.GUNS, 0, 1200, WeaponStats::spinUpTicks, (b, v) -> b.spinUp(v.intValue()),
                    "Ticks the trigger has to be held before the first shot, while the barrels spin up. 0 = none."),
            Stat.whole("reloadTicksPerRound", For.ALL, 1, 1200, WeaponStats::reloadTicksPerRound, (b, v) -> b.reloadPerRound(v.intValue()),
                    "Ticks to load one round (weapons reload one round at a time). The reload upgrade shortens it."),
            Stat.whole("ammoPerRound", For.ALL, 0, 64, WeaponStats::ammoPerRound, (b, v) -> b.ammoPerRound(v.intValue()),
                    "Ammo items used per round loaded (rockets for the rocket launcher). 0 makes reloading free."),
            Stat.decimal("spreadDegrees", For.GUNS, 0.0, 45.0, WeaponStats::spreadDegrees, (b, v) -> b.spread(v.floatValue()),
                    "How far each pellet may stray from the crosshair when firing from the hip, in degrees. The accuracy upgrade reduces it."),
            Stat.percent("aimSpreadPercent", For.GUNS, WeaponStats::aimSpreadFactor, (b, v) -> b.aimSpread(v.floatValue()),
                    "Spread while aiming down sights, in percent of the hip-fire spread (50 = half, 0 = dead on)."),
            Stat.decimal("aimZoom", For.UNSCOPED, 1.0, 10.0, WeaponStats::aimZoom, (b, v) -> b.aimZoom(v.floatValue()),
                    "Zoom while aiming down sights without a sight part (1.1 = 1.1x). A sight part replaces it."),
            Stat.decimal("recoilDegrees", For.ALL, 0.0, 90.0, WeaponStats::recoilDegrees, (b, v) -> b.recoil(v.floatValue()),
                    "How far each shot kicks the view up, in degrees. The recoil upgrade reduces it."),
            Stat.decimal("bulletSpeed", For.GUNS, 0.1, 30.0, WeaponStats::bulletSpeed, (b, v) -> b.bulletSpeed(v.floatValue()),
                    "Bullet speed in blocks per tick. Speed times lifetime is how far bullets reach; faster bullets also drop less."),
            Stat.whole("bulletLifetimeTicks", For.GUNS, 1, 600, WeaponStats::bulletLifetimeTicks, (b, v) -> b.bulletLifetime(v.intValue()),
                    "Ticks a bullet flies before it disappears, if it hits nothing."),
            Stat.decimal("rocketSpeed", For.ROCKETS, 0.1, 10.0, WeaponStats::bulletSpeed, (b, v) -> b.bulletSpeed(v.floatValue()),
                    "Rocket speed in blocks per tick. The turn rate ([rocketLauncher] turnDegrees) is tuned to the default."),
            Stat.whole("rocketLifetimeTicks", For.ROCKETS, 1, 1200, WeaponStats::bulletLifetimeTicks, (b, v) -> b.bulletLifetime(v.intValue()),
                    "Ticks a rocket flies before its fuel runs out and it bursts."),
            Stat.decimal("knockback", For.GUNS, 0.0, 10.0, WeaponStats::knockback, (b, v) -> b.knockback(v.floatValue()),
                    "Knockback of each pellet that hits (a sword hit is 0.4). Knockback resistance reduces it."),
            Stat.percent("armorPiercingPercent", For.GUNS, WeaponStats::armorPiercing, (b, v) -> b.armorPiercing(v.floatValue()),
                    "Share of the target's armor that bullets ignore, in percent. Protection enchantments still count in full. The penetration upgrade adds to it."),
            Stat.decimal("hearingRange", For.ALL, 1.0, 512.0, WeaponStats::soundRange, (b, v) -> b.soundRange(v.floatValue()),
                    "Blocks within which other players hear a shot. The suppressor upgrade shortens it."));

    // A weapon's setting and its value in the config.
    private record Setting(Stat stat, ModConfigSpec.ConfigValue<?> value) {
    }

    private static final Map<String, List<Setting>> SECTIONS = new HashMap<>();
    private static ModConfigSpec.IntValue switchTicks;
    private static ModConfigSpec.IntValue shieldDurabilityPerBullet;

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Weapon stats, one section per weapon. Upgrade parts ([weaponUpgrades]) change them further.",
                "Changes apply as soon as the file is saved, for connected players too.").push("weapons");
        switchTicks = builder
                .comment("Ticks after a shot before a different kind of gun can fire (20 ticks = 1 second). Guns of the same kind share",
                        "their fire interval, so a hotbar full of shotguns fires no faster than one.")
                .defineInRange("switchTicks", 8, 0, 1200);
        shieldDurabilityPerBullet = builder
                .comment("Durability every bullet costs the shield that stops it, at least (a shield has 336). Heavier hits cost more, as in",
                        "vanilla. With 0, a shield stops bullets of less than 3 damage forever.")
                .defineInRange("shieldDurabilityPerBullet", 5, 0, 1000);
        for (Map.Entry<String, WeaponStats> weapon : DEFAULTS.entrySet()) {
            WeaponStats defaults = weapon.getValue();
            List<Setting> settings = new ArrayList<>();
            builder.push(weapon.getKey());
            for (Stat stat : STATS) {
                if (stat.applies().test.test(defaults)) {
                    settings.add(new Setting(stat, stat.define(builder, defaults)));
                }
            }
            builder.pop();
            SECTIONS.put(weapon.getKey(), List.copyOf(settings));
        }
        builder.pop();
    }

    public static int switchTicks() {
        return ServerConfig.SPEC.isLoaded() ? switchTicks.get() : switchTicks.getDefault();
    }

    public static int shieldDurabilityPerBullet() {
        return ServerConfig.SPEC.isLoaded() ? shieldDurabilityPerBullet.get() : shieldDurabilityPerBullet.getDefault();
    }

    // A weapon's stats as the server configures them, before upgrades. Before the config is loaded (e.g. in the main
    // menu), and for a weapon without a section, they are the defaults.
    public static WeaponStats stats(Item weapon, WeaponStats defaults) {
        return ServerConfig.SPEC.isLoaded() ? read(weapon, defaults, false) : defaults;
    }

    // The stats the config's own default values give, which must be the defaults again (checked by a game test).
    public static WeaponStats statsFromConfigDefaults(Item weapon, WeaponStats defaults) {
        return read(weapon, defaults, true);
    }

    private static WeaponStats read(Item weapon, WeaponStats defaults, boolean configDefaults) {
        List<Setting> settings = SECTIONS.get(BuiltInRegistries.ITEM.getKey(weapon).getPath());
        if (settings == null) {
            return defaults;
        }
        WeaponStats.Builder builder = defaults.toBuilder();
        for (Setting setting : settings) {
            setting.stat().read(builder, configDefaults ? setting.value().getDefault() : setting.value().get());
        }
        return builder.build();
    }

    private WeaponConfig() {
    }
}
