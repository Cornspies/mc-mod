package com.cornspies.fusionfactions.client.datagen;

import java.util.List;
import java.util.stream.Stream;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.compat.mekanism.MekaSuitModules;
import com.cornspies.fusionfactions.crafting.HeavyWeaponRecipesCondition;
import com.cornspies.fusionfactions.crafting.WeaponUpgradeRecipe;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.missile.MissileType;
import com.cornspies.fusionfactions.registry.ModItems;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import mekanism.api.MekanismRegistries;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalIds;
import mekanism.api.datagen.recipe.builder.PressurizedReactionRecipeBuilder;
import mekanism.api.recipes.ingredients.creator.IngredientCreatorAccess;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tags.MekanismTags;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeBuilder;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.RecipeUnlockAdvancementBuilder;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.Tags;

// Recipes. Weapons (D27) are built from three parts (barrel, core, grip); the auto pistol and SMG are upgrades of the
// previous weapon, as in Fusion Warfare, and the sniper rifle and gatling gun recipes only load if the startup config
// allows them (D26). Since Phase 3 the parts, the missile blocks and the missiles come out of the machines (D72, D74,
// DESIGN.md §6b.5); generators, cables and the machines themselves are crafted, so a factory can be started. All materials
// are Mekanism's and GregTech's (D116): guns and their ammo need none of GregTech's, missiles and rockets do (D115).
public class ModRecipeProvider extends RecipeProvider {
    // GregTech's own tags: electronic circuits and batteries by their voltage.
    private static final TagKey<Item> CIRCUITS_LV = item("gtceu", "circuits/lv");
    private static final TagKey<Item> CIRCUITS_MV = item("gtceu", "circuits/mv");
    private static final TagKey<Item> CIRCUITS_HV = item("gtceu", "circuits/hv");
    private static final TagKey<Item> BATTERIES_LV = item("gtceu", "batteries/lv");
    private static final TagKey<Item> STEEL = c("ingots/steel");

    private final HolderGetter<Chemical> chemicals;
    private final HolderGetter<Fluid> fluids;

    public ModRecipeProvider(BootstrapContext<Recipe<?>> recipes, BootstrapContext<Advancement> advancements) {
        super(recipes, advancements);
        this.chemicals = recipes.lookup(MekanismRegistries.Keys.CHEMICAL);
        this.fluids = recipes.lookup(Registries.FLUID);
    }

    // A gun built from another gun and some parts. It keeps the old gun's upgrade parts (WeaponUpgradeRecipe).
    private void weaponUpgrade(Item result, Item from, Item... parts) {
        List<Ingredient> ingredients = Stream.concat(Stream.of(from), Stream.of(parts)).map(Ingredient::of).toList();
        ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, BuiltInRegistries.ITEM.getKey(result));
        RecipeUnlockAdvancementBuilder advancement = new RecipeUnlockAdvancementBuilder();
        advancement.unlockedBy(getHasName(from), this.has(from));
        this.output.accept(key, new WeaponUpgradeRecipe(RecipeBuilder.createCraftingCommonInfo(true), RecipeBuilder.createCraftingBookInfo(RecipeCategory.COMBAT, null),
                new ItemStackTemplate(result), ingredients), advancement.build(this.output, key, RecipeCategory.COMBAT));
    }

    @Override
    protected void buildRecipes() {
        // Power (D67, DESIGN.md §6b.3): crafted, because the machines need power before they can make anything.
        this.shaped(RecipeCategory.REDSTONE, ModItems.COMBUSTION_GENERATOR.get())
                .pattern("III")
                .pattern("CFC")
                .pattern("IRI")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('F', Items.FURNACE)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .unlockedBy(getHasName(Items.FURNACE), this.has(Items.FURNACE))
                .save(this.output);
        this.shaped(RecipeCategory.REDSTONE, ModItems.SOLAR_PANEL.get())
                .pattern("GGG")
                .pattern("SDS")
                .pattern("III")
                .define('G', Tags.BlockItems.GLASS_PANES.item())
                .define('S', STEEL)
                .define('D', Items.DAYLIGHT_DETECTOR)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_steel", this.has(STEEL))
                .save(this.output);
        this.shaped(RecipeCategory.REDSTONE, ModItems.FE_CABLE.get(), 8)
                .pattern("KKK")
                .pattern("CCC")
                .pattern("KKK")
                .define('K', Items.DRIED_KELP)
                .define('C', Tags.Items.INGOTS_COPPER)
                .unlockedBy(getHasName(Items.COPPER_INGOT), this.has(Tags.Items.INGOTS_COPPER))
                .save(this.output);
        this.shaped(RecipeCategory.REDSTONE, ModItems.CHARGING_STATION.get())
                .pattern("ICI")
                .pattern("SRS")
                .pattern("III")
                .define('I', Tags.Items.INGOTS_IRON)
                .define('C', Tags.Items.INGOTS_COPPER)
                .define('S', STEEL)
                .define('R', Tags.BlockItems.STORAGE_BLOCKS_REDSTONE.item())
                .unlockedBy("has_steel", this.has(STEEL))
                .save(this.output);

        this.redstoneBlocks();
        this.machines();
        this.fuels();
        this.fabricating();
        this.assembling();

        this.shapeless(RecipeCategory.COMBAT, ModItems.AMMO.get(), 8)
                .requires(Tags.Items.INGOTS_COPPER)
                .requires(Tags.Items.GUNPOWDERS)
                .requires(Tags.Items.DUSTS_REDSTONE)
                .unlockedBy(getHasName(Items.GUNPOWDER), this.has(Tags.Items.GUNPOWDERS))
                .save(this.output);

        // Weapon workbench (D30): a crafting table fitted with weapon parts.
        this.shaped(RecipeCategory.MISC, ModItems.WEAPON_WORKBENCH.get())
                .pattern("IFI")
                .pattern("BCG")
                .pattern("III")
                .define('I', Items.IRON_INGOT)
                .define('F', ModItems.FUSION_CORE.get())
                .define('B', ModItems.BARREL.get())
                .define('C', Items.CRAFTING_TABLE)
                .define('G', ModItems.GRIP.get())
                .unlockedBy(getHasName(ModItems.FUSION_CORE.get()), this.has(ModItems.FUSION_CORE.get()))
                .save(this.output);

        this.shapeless(RecipeCategory.COMBAT, ModItems.PISTOL.get())
                .requires(ModItems.BARREL.get())
                .requires(ModItems.FUSION_CORE.get())
                .requires(ModItems.GRIP.get())
                .unlockedBy(getHasName(ModItems.FUSION_CORE.get()), this.has(ModItems.FUSION_CORE.get()))
                .save(this.output);
        this.weaponUpgrade(ModItems.AUTO_PISTOL.get(), ModItems.PISTOL.get(), ModItems.FUSION_CORE.get());
        this.weaponUpgrade(ModItems.SMG.get(), ModItems.AUTO_PISTOL.get(), ModItems.BARREL.get(), ModItems.GRIP.get());
        this.shapeless(RecipeCategory.COMBAT, ModItems.SHOTGUN.get())
                .requires(ModItems.BARREL.get(), 2)
                .requires(ModItems.FUSION_CORE.get())
                .requires(ModItems.GRIP.get())
                .unlockedBy(getHasName(ModItems.FUSION_CORE.get()), this.has(ModItems.FUSION_CORE.get()))
                .save(this.output);

        RecipeOutput heavyWeapons = this.output.withConditions(HeavyWeaponRecipesCondition.INSTANCE);
        this.shapeless(RecipeCategory.COMBAT, ModItems.SNIPER_RIFLE.get())
                .requires(ModItems.BARREL.get(), 2)
                .requires(ModItems.FUSION_CORE.get(), 2)
                .requires(ModItems.GRIP.get())
                .requires(Items.SPYGLASS)
                .unlockedBy(getHasName(ModItems.FUSION_CORE.get()), this.has(ModItems.FUSION_CORE.get()))
                .save(heavyWeapons);
        this.shapeless(RecipeCategory.COMBAT, ModItems.GATLING_GUN.get())
                .requires(ModItems.BARREL.get(), 4)
                .requires(ModItems.FUSION_CORE.get(), 2)
                .requires(ModItems.GRIP.get())
                .requires(c("storage_blocks/steel"))
                .unlockedBy(getHasName(ModItems.FUSION_CORE.get()), this.has(ModItems.FUSION_CORE.get()))
                .save(heavyWeapons);
    }

    // Redstone by hand, as in vanilla. GregTech's setting disableManualCompression takes vanilla's two recipes away by their names
    // and leaves blocks of redstone to its compressor; the assembler needs one, so every gun would have to wait for that (D117).
    private void redstoneBlocks() {
        this.shaped(RecipeCategory.REDSTONE, Items.REDSTONE_BLOCK)
                .pattern("RRR")
                .pattern("RRR")
                .pattern("RRR")
                .define('R', Items.REDSTONE)
                .unlockedBy(getHasName(Items.REDSTONE), this.has(Items.REDSTONE))
                .save(this.output, key("redstone_block"));
        this.shapeless(RecipeCategory.REDSTONE, Items.REDSTONE, 9)
                .requires(Items.REDSTONE_BLOCK)
                .unlockedBy(getHasName(Items.REDSTONE_BLOCK), this.has(Items.REDSTONE_BLOCK))
                .save(this.output, key("redstone"));
    }

    // The machines (D70), crafted from vanilla items and steel, which Mekanism's first machine makes.
    private void machines() {
        this.shaped(RecipeCategory.MISC, ModItems.machine(Machine.CIRCUIT_FABRICATOR))
                .pattern("SRS")
                .pattern("CDC")
                .pattern("III")
                .define('S', STEEL)
                .define('R', Tags.Items.DUSTS_REDSTONE)
                .define('C', Items.COMPARATOR)
                .define('D', Tags.Items.GEMS_DIAMOND)
                .define('I', Tags.Items.INGOTS_IRON)
                .unlockedBy("has_steel", this.has(STEEL))
                .save(this.output);
        this.shaped(RecipeCategory.MISC, ModItems.machine(Machine.ASSEMBLER))
                .pattern("SSS")
                .pattern("PCP")
                .pattern("IRI")
                .define('S', STEEL)
                .define('P', Items.PISTON)
                .define('C', Items.CRAFTING_TABLE)
                .define('I', Tags.Items.INGOTS_IRON)
                .define('R', Tags.BlockItems.STORAGE_BLOCKS_REDSTONE.item())
                .unlockedBy("has_steel", this.has(STEEL))
                .save(this.output);
    }

    // The two solid fuels. GregTech's mixer makes the first one from aluminium powder and saltpeter, the oxidizer. Tier II missiles
    // burn the second one, bound with a plastic in Mekanism's reaction chamber (D92). Its ethene takes biofuel, a reaction chamber
    // and a condenser: a chemical plant that raiders can find.
    private void fuels() {
        GTRecipeTypes.MIXER_RECIPES.recipeBuilder(FusionFactions.id("rocket_fuel"))
                .inputItems(c("dusts/aluminium"))
                .inputItems(c("dusts/saltpeter"), 2)
                // As an ingredient, because item stacks don't exist yet when data is generated.
                .outputItems(Ingredient.of(ModItems.ROCKET_FUEL.get()), 2)
                .EUt(GTValues.VA[GTValues.LV])
                .duration(200)
                .save(this.output);
        PressurizedReactionRecipeBuilder.reaction(IngredientCreatorAccess.item().from(ModItems.ROCKET_FUEL),
                IngredientCreatorAccess.fluid().from(this.fluids, MekanismTags.Fluids.ETHENE, 100),
                IngredientCreatorAccess.chemicalStack().from(this.chemicals, ChemicalIds.OXYGEN, 100), 100, new ItemStackTemplate(ModItems.COMPOSITE_FUEL.get()))
                .experience(0.2F)
                .unlockedBy(getHasName(ModItems.ROCKET_FUEL.get()), this.has(ModItems.ROCKET_FUEL.get()))
                .save(this.output, key("mekanism/reaction/composite_fuel"));
    }

    // Circuit fabricator: the three chips (D71), each built on the one before, on a control circuit of Mekanism's (D92) and an
    // electronic circuit of GregTech's (D115). The chips are no circuits themselves, or they would be a way around both mods' own.
    private void fabricating() {
        this.machine(Machine.CIRCUIT_FABRICATOR, ModItems.BASIC_CHIP.get(), 1)
                .input(this.tag(CIRCUITS_LV), 1)
                .input(this.tag(c("circuits/basic")), 1)
                .input(this.tag(Tags.Items.INGOTS_COPPER), 1)
                .save(this.output, "basic_chip");
        this.machine(Machine.CIRCUIT_FABRICATOR, ModItems.ADVANCED_CHIP.get(), 1)
                .input(ModItems.BASIC_CHIP.get())
                .input(this.tag(CIRCUITS_MV), 1)
                .input(this.tag(c("circuits/advanced")), 1)
                .input(this.tag(c("dusts/rare_earth")), 1)
                .ticks(300)
                .save(this.output, "advanced_chip");
        this.machine(Machine.CIRCUIT_FABRICATOR, ModItems.MILITARY_CHIP.get(), 1)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(this.tag(CIRCUITS_HV), 1)
                .input(this.tag(c("circuits/elite")), 1)
                .input(this.tag(c("dusts/lithium")), 2)
                .ticks(400)
                .energy(100)
                .save(this.output, "military_chip");
    }

    // Assembler (D74): the weapons' parts, the missile blocks and the missiles. The weapons' parts take steel and a control circuit,
    // which Mekanism makes in one evening. Everything else takes plates, frames, chips and components of GregTech (D115).
    private void assembling() {
        Ingredient iron = this.tag(Tags.Items.INGOTS_IRON);
        Ingredient copper = this.tag(Tags.Items.INGOTS_COPPER);
        Ingredient steel = this.tag(STEEL);
        Ingredient steelPlate = this.tag(c("plates/steel"));
        Ingredient aluminiumPlate = this.tag(c("plates/aluminium"));
        Ingredient redstone = this.tag(Tags.Items.DUSTS_REDSTONE);
        Ingredient redstoneBlock = this.tag(Tags.BlockItems.STORAGE_BLOCKS_REDSTONE.item());
        Ingredient glassPane = this.tag(Tags.BlockItems.GLASS_PANES.item());

        // Weapon parts (D72).
        this.machine(Machine.ASSEMBLER, ModItems.BARREL.get(), 1).input(steel, 2).input(iron, 1).input(copper, 1).save(this.output, "barrel");
        this.machine(Machine.ASSEMBLER, ModItems.GRIP.get(), 1).input(this.tag(Tags.Items.LEATHERS), 2).input(iron, 1).save(this.output, "grip");
        this.machine(Machine.ASSEMBLER, ModItems.FUSION_CORE.get(), 1)
                .input(this.tag(c("circuits/basic")), 1)
                .input(Items.AMETHYST_SHARD)
                .input(steel, 1)
                .save(this.output, "fusion_core");

        this.machine(Machine.ASSEMBLER, ModItems.AIRFRAME.get(), 1).input(steelPlate, 4).input(this.tag(c("frames/steel")), 1).save(this.output, "airframe");

        // Missile blocks (DESIGN.md §6.4, §6b.5).
        this.machine(Machine.ASSEMBLER, ModItems.TARGET_DESIGNATOR.get(), 1)
                .input(Items.SPYGLASS)
                .input(ModItems.BASIC_CHIP.get())
                .input(GTItems.EMITTER_LV)
                .input(steelPlate, 2)
                .save(this.output, "target_designator");
        this.machine(Machine.ASSEMBLER, ModItems.MISSILE_LAUNCHER.get(), 1)
                .input(aluminiumPlate, 4)
                .input(this.tag(Tags.BlockItems.OBSIDIANS.item()), 2)
                .input(MekanismBlocks.STEEL_CASING)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(Items.DISPENSER)
                .ticks(200)
                .save(this.output, "missile_launcher");
        this.machine(Machine.ASSEMBLER, ModItems.SILO_CASING.get(), 8)
                .input(this.tag(c("ingots/refined_obsidian")), 4)
                .input(steelPlate, 4)
                .input(aluminiumPlate, 4)
                .save(this.output, "silo_casing");
        this.machine(Machine.ASSEMBLER, ModItems.SILO_HATCH.get(), 1)
                .input(ModItems.SILO_CASING.get(), 2)
                .input(Items.IRON_TRAPDOOR)
                .input(aluminiumPlate, 2)
                .input(redstone, 1)
                .save(this.output, "silo_hatch");
        this.machine(Machine.ASSEMBLER, ModItems.SILO_CONTROLLER.get(), 1)
                .input(ModItems.SILO_CASING.get(), 2)
                .input(ModItems.MISSILE_LAUNCHER.get())
                .input(ModItems.MILITARY_CHIP.get())
                .input(redstoneBlock, 1)
                .ticks(300)
                .save(this.output, "silo_controller");
        this.machine(Machine.ASSEMBLER, ModItems.RADAR.get(), 1)
                .input(aluminiumPlate, 4)
                .input(GTItems.SENSOR_LV)
                .input(GTItems.EMITTER_LV)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(redstoneBlock, 1)
                .ticks(200)
                .save(this.output, "radar");
        this.machine(Machine.ASSEMBLER, ModItems.INTERCEPTOR.get(), 1)
                .input(aluminiumPlate, 4)
                .input(GTItems.ELECTRIC_MOTOR_LV, 2)
                .input(Items.DISPENSER)
                .input(ModItems.ADVANCED_CHIP.get())
                .ticks(200)
                .save(this.output, "interceptor");

        // Interceptor ammo (D66): an airframe, rocket fuel and a basic chip make four.
        this.machine(Machine.ASSEMBLER, ModItems.INTERCEPTOR_ROCKET.get(), 4)
                .input(ModItems.AIRFRAME.get())
                .input(ModItems.ROCKET_FUEL.get())
                .input(ModItems.BASIC_CHIP.get())
                .save(this.output, "interceptor_rocket");

        // Rocket launcher gear (D62, D63, D65, DESIGN.md §6b.6, §6b.7). The launcher itself is crate-only. Recipes differ in the kinds
        // of items they take, not only in amounts: the battery sets rockets apart from an explosive missile I.
        this.machine(Machine.ASSEMBLER, ModItems.ROCKET.get(), 4)
                .input(ModItems.AIRFRAME.get())
                .input(ModItems.ROCKET_FUEL.get())
                .input(ModItems.BASIC_CHIP.get())
                .input(this.tag(BATTERIES_LV), 1)
                .input(Items.TNT)
                .energy(60)
                .ticks(200)
                .save(this.output, "rocket");
        this.machine(Machine.ASSEMBLER, ModItems.TACTICAL_HELMET.get(), 1)
                .input(aluminiumPlate, 3)
                .input(this.tag(Tags.Items.GEMS_DIAMOND), 2)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(glassPane, 1)
                .ticks(200)
                .save(this.output, "tactical_helmet");
        this.machine(Machine.ASSEMBLER, ModItems.THREAT_WARNING_IMPLANT.get(), 1)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(this.tag(Tags.Items.INGOTS_GOLD), 1)
                .input(redstone, 2)
                .input(Items.AMETHYST_SHARD)
                .ticks(200)
                .save(this.output, "threat_warning_implant");
        // The same for the MekaSuit's helmet (D101).
        new MachineRecipeBuilder(Machine.ASSEMBLER, MekaSuitModules.threatWarningUnit())
                .input(MekanismItems.MODULE_BASE.get())
                .input(ModItems.THREAT_WARNING_IMPLANT.get())
                .ticks(200)
                .save(this.output, "threat_warning_unit");
        this.machine(Machine.ASSEMBLER, ModItems.HANDHELD_RADAR.get(), 1)
                .input(ModItems.ADVANCED_CHIP.get())
                .input(this.tag(BATTERIES_LV), 1)
                .input(GTItems.SENSOR_LV)
                .input(aluminiumPlate, 2)
                .input(glassPane, 1)
                .ticks(200)
                .save(this.output, "handheld_radar");

        // Missiles (D48, D71): airframes, rocket fuel, the tier's chip and the type's payload. Tier III stays crate-only
        // (D57).
        this.missile(MissileType.EXPLOSIVE, List.of(payload(Items.TNT, 2)), List.of(payload(Items.TNT, 4)));
        this.missile(MissileType.BREACHING, List.of(payload(this.tag(Tags.Items.GEMS_DIAMOND), 1), payload(Items.TNT, 1)),
                List.of(payload(Ingredient.of(Items.NETHERITE_SCRAP), 2), payload(Items.TNT, 2)));
        this.missile(MissileType.EMP, List.of(payload(this.tag(BlockItemTags.LIGHTNING_RODS.item()), 2)),
                List.of(payload(this.tag(BlockItemTags.LIGHTNING_RODS.item()), 2), payload(this.tag(Tags.BlockItems.STORAGE_BLOCKS_REDSTONE.item()), 2)));
        this.missile(MissileType.INCENDIARY, List.of(payload(Items.BLAZE_POWDER, 4), payload(Items.TNT, 1)),
                List.of(payload(Items.BLAZE_ROD, 4), payload(Items.TNT, 2)));
    }

    private record Payload(Ingredient ingredient, int count) {
    }

    private static Payload payload(Ingredient ingredient, int count) {
        return new Payload(ingredient, count);
    }

    private static Payload payload(ItemLike item, int count) {
        return new Payload(Ingredient.of(item), count);
    }

    // Tier I: an airframe, 2 rocket fuel and a basic chip; tier II: 2 airframes, 4 composite fuel and an advanced chip.
    private void missile(MissileType type, List<Payload> tierOne, List<Payload> tierTwo) {
        for (int tier = 1; tier <= 2; tier++) {
            MachineRecipeBuilder builder = this.machine(Machine.ASSEMBLER, ModItems.missile(type, tier).get(), 1)
                    .input(ModItems.AIRFRAME.get(), tier)
                    .input(tier == 1 ? ModItems.ROCKET_FUEL.get() : ModItems.COMPOSITE_FUEL.get(), 2 * tier)
                    .input(ModItems.chip(tier))
                    .ticks(200 * tier)
                    .energy(80);
            for (Payload payload : tier == 1 ? tierOne : tierTwo) {
                builder.input(payload.ingredient(), payload.count());
            }
            builder.save(this.output, type.getSerializedName() + "_missile_" + tier);
        }
    }

    private MachineRecipeBuilder machine(Machine machine, ItemLike result, int count) {
        return new MachineRecipeBuilder(machine, new ItemStackTemplate(result.asItem(), count));
    }

    // A common c: item tag (D47), such as c:ingots/steel.
    private static TagKey<Item> c(String path) {
        return item("c", path);
    }

    private static TagKey<Item> item(String namespace, String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static ResourceKey<Recipe<?>> key(String path) {
        return ResourceKey.create(Registries.RECIPE, FusionFactions.id(path));
    }
}
