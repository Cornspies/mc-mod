package com.cornspies.fusionfactions.registry;

import java.util.Map;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.resources.Identifier;

// What the mod had of its own before it required Mekanism and GregTech (D92, D116). Whatever is left of it in a world turns into
// theirs as soon as it is loaded.
public final class OldNames {
    // As blocks and as items.
    private static final Map<String, String> BLOCKS = Map.ofEntries(
            Map.entry("bauxite_ore", "gtceu:bauxite_ore"),
            Map.entry("deepslate_bauxite_ore", "gtceu:deepslate_bauxite_ore"),
            Map.entry("niter_ore", "gtceu:saltpeter_ore"),
            Map.entry("deepslate_niter_ore", "gtceu:deepslate_saltpeter_ore"),
            Map.entry("rare_earth_ore", "gtceu:monazite_ore"),
            Map.entry("deepslate_rare_earth_ore", "gtceu:deepslate_monazite_ore"),
            Map.entry("lithium_ore", "gtceu:lithium_ore"),
            Map.entry("deepslate_lithium_ore", "gtceu:deepslate_lithium_ore"),
            // The machines that do their work now.
            Map.entry("crusher", "mekanism:crusher"),
            Map.entry("chemical_mixer", "gtceu:lv_mixer"));
    private static final Map<String, String> ITEMS = Map.ofEntries(
            Map.entry("raw_bauxite", "gtceu:raw_bauxite"),
            Map.entry("niter", "gtceu:saltpeter_dust"),
            Map.entry("raw_rare_earth", "gtceu:raw_monazite"),
            Map.entry("raw_lithium", "gtceu:raw_lithium"),
            Map.entry("aluminum_ingot", "gtceu:aluminium_ingot"),
            Map.entry("aluminum_dust", "gtceu:aluminium_dust"),
            Map.entry("rare_earth_dust", "gtceu:rare_earth_dust"),
            // GregTech has no ingots of lithium.
            Map.entry("lithium_ingot", "mekanism:dust_lithium"),
            Map.entry("lithium_dust", "mekanism:dust_lithium"),
            Map.entry("silicon_dust", "gtceu:silicon_dust"),
            Map.entry("silicon", "gtceu:silicon_ingot"),
            Map.entry("silicon_wafer", "gtceu:silicon_wafer"),
            Map.entry("battery", "gtceu:lv_lithium_battery"));

    // Before the two are registered.
    public static void addAliases() {
        BLOCKS.forEach((old, now) -> {
            ModBlocks.BLOCKS.addAlias(FusionFactions.id(old), Identifier.parse(now));
            ModItems.ITEMS.addAlias(FusionFactions.id(old), Identifier.parse(now));
        });
        ITEMS.forEach((old, now) -> ModItems.ITEMS.addAlias(FusionFactions.id(old), Identifier.parse(now)));
    }

    private OldNames() {
    }
}
