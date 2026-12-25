package com.cornspies.fusionfactions.registry;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModTags {
    // Blocks no missile breaks, not even a breaching one (D51). Admins can add blocks with a datapack.
    public static final TagKey<Block> MISSILE_IMMUNE = TagKey.create(Registries.BLOCK, FusionFactions.id("missile_immune"));

    // Blocks that don't spill their contents: a missile leaves them behind as an item with everything inside (D52, D88).
    // Admins can add blocks of other mods.
    public static final TagKey<Block> MISSILE_DROPS = TagKey.create(Registries.BLOCK, FusionFactions.id("missile_drops"));

    // What keeps an EMP out if it is between the impact and a block or a player: lead (D89).
    public static final TagKey<Block> EMP_SHIELDING = TagKey.create(Registries.BLOCK, FusionFactions.id("emp_shielding"));

    // What GregTech's world accelerator leaves alone (D111): what raids and supply drops are about keeps its own time.
    public static final TagKey<Block> NOT_ACCELERATED = TagKey.create(Registries.BLOCK, FusionFactions.id("not_accelerated"));

    // Aluminum from any mod (D47), like our own ingot.
    public static final TagKey<Item> INGOTS_ALUMINUM = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "ingots/aluminum"));

    // What repairs the tactical helmet (D63) on an anvil.
    public static final TagKey<Item> REPAIRS_TACTICAL_ARMOR = TagKey.create(Registries.ITEM, FusionFactions.id("repairs_tactical_armor"));

    private ModTags() {
    }
}
