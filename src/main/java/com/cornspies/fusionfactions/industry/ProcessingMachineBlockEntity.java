package com.cornspies.fusionfactions.industry;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.power.MachineBlockEntity;
import com.cornspies.fusionfactions.power.MachineMenu;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModMenuTypes;
import com.cornspies.fusionfactions.registry.ModRecipes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

// A processing machine (D70, DESIGN.md §6b.4): finds the recipe its input slots make, works on it while it has the
// FE it costs (if power is required) and room in its output slot, then takes the inputs and adds the result. Changing
// the inputs to another recipe starts over. Hoppers fill the inputs from the top and sides and empty the output from
// below; each input slot holds one kind of item, so a hopper can't fill every slot with the same thing.
// A player can choose one recipe (D87): then it builds nothing else, and hoppers only bring what that recipe needs.
public class ProcessingMachineBlockEntity extends MachineBlockEntity {
    public enum Status {
        IDLE,
        WORKING,
        NO_POWER,
        OUTPUT_FULL,
        SHUT_DOWN
    }

    private static final int CAPACITY = 50_000;
    private static final int MAX_INSERT = 2_000;
    // How long it doesn't look for a recipe again after it found none.
    private static final int REST_TICKS = 20;
    // Data slots: progress, ticks the recipe takes, energy per mille, status, FE per tick of the recipe, the chosen
    // recipe's number, seconds left of an EMP shutdown.
    public static final int DATA_COUNT = 7;
    // Number of a recipe in a machine's list (MachineRecipe.list, counted from 1): also the button that chooses it.
    public static final int ANY_RECIPE = 0;

    private final Machine machine;
    private final RecipeManager.CachedCheck<MachineRecipeInput, MachineRecipe> check;
    // The recipe a player has chosen. Null: whatever its inputs make.
    private @Nullable ResourceKey<Recipe<?>> chosen;
    private @Nullable ResourceKey<Recipe<?>> current;
    private int progress;
    private int total;
    private int energyPerTick;
    private Status status = Status.IDLE;
    // Any change to the machine ends the rest early (setChanged). It still ends by itself, since a datapack reload can
    // bring new recipes.
    private int restTicks;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            ProcessingMachineBlockEntity machine = ProcessingMachineBlockEntity.this;
            return switch (index) {
                case 0 -> Math.min(machine.progress, Short.MAX_VALUE);
                case 1 -> Math.min(machine.total, Short.MAX_VALUE);
                case 2 -> machine.energy.perMille();
                case 3 -> machine.status.ordinal();
                case 4 -> Math.min(machine.energyPerTick, Short.MAX_VALUE);
                case 5 -> machine.chosenNumber();
                default -> machine.energy.shutdownSeconds();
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

    public ProcessingMachineBlockEntity(Machine machine, BlockPos pos, BlockState state) {
        super(ModBlockEntityTypes.machine(machine), pos, state, machine.inputCount() + 1, CAPACITY, MAX_INSERT, 0);
        this.machine = machine;
        this.check = RecipeManager.createCheck(ModRecipes.type(machine));
    }

    public Machine machine() {
        return this.machine;
    }

    private int outputSlot() {
        return this.machine.inputCount();
    }

    private MachineRecipeInput input() {
        return new MachineRecipeInput(this.items.subList(0, this.machine.inputCount()));
    }

    private List<RecipeHolder<MachineRecipe>> recipes() {
        return this.level instanceof ServerLevel server ? MachineRecipe.list(server.recipeAccess().recipeMap(), this.machine) : List.of();
    }

    private int chosenNumber() {
        if (this.chosen == null) {
            return ANY_RECIPE;
        }
        List<RecipeHolder<MachineRecipe>> recipes = this.recipes();
        for (int i = 0; i < recipes.size(); i++) {
            if (recipes.get(i).id().equals(this.chosen)) {
                return i + 1;
            }
        }
        return ANY_RECIPE;
    }

    // A player chooses a recipe by its number in the list.
    @Override
    protected boolean clickButton(int button) {
        List<RecipeHolder<MachineRecipe>> recipes = this.recipes();
        if (!this.machine.hasRecipeChoice() || button < ANY_RECIPE || button > recipes.size()) {
            return false;
        }
        this.chosen = button == ANY_RECIPE ? null : recipes.get(button - 1).id();
        this.setChanged();
        return true;
    }

    private @Nullable RecipeHolder<MachineRecipe> chosenRecipe() {
        if (this.chosen == null || !(this.level instanceof ServerLevel server)) {
            return null;
        }
        RecipeHolder<?> holder = server.recipeAccess().recipeMap().byKey(this.chosen);
        return holder != null && holder.value() instanceof MachineRecipe recipe && recipe.machine() == this.machine
                ? new RecipeHolder<>(this.chosen, recipe) : null;
    }

    // What the machine can build from its input slots.
    private @Nullable RecipeHolder<MachineRecipe> findRecipe(ServerLevel level, MachineRecipeInput input) {
        if (input.isEmpty()) {
            return null;
        }
        RecipeHolder<MachineRecipe> chosen = this.chosenRecipe();
        if (chosen != null) {
            return chosen.value().claim(input, true) == null ? null : chosen;
        }
        // Also if a datapack has taken the chosen recipe away.
        return this.check.getRecipeFor(input, level).orElse(null);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        this.restTicks = 0;
    }

    @Override
    public void serverTick(ServerLevel level) {
        if (this.energy.isShutDown()) {
            this.stop(Status.SHUT_DOWN);
            return;
        }
        if (this.restTicks > 0) {
            this.restTicks--;
            this.stop(Status.IDLE);
            return;
        }
        MachineRecipeInput input = this.input();
        RecipeHolder<MachineRecipe> holder = this.findRecipe(level, input);
        if (holder == null) {
            this.stop(Status.IDLE);
            this.current = null;
            this.progress = 0;
            this.restTicks = REST_TICKS;
            return;
        }
        MachineRecipe recipe = holder.value();
        if (!holder.id().equals(this.current)) {
            // Right after loading, the recipe isn't known yet and the saved progress belongs to this one.
            if (this.current != null) {
                this.progress = 0;
            }
            this.current = holder.id();
        }
        this.total = recipe.ticks();
        this.energyPerTick = recipe.energyPerTick();
        ItemStack result = recipe.assemble(input);
        if (!this.fits(result)) {
            this.stop(Status.OUTPUT_FULL);
            return;
        }
        if (MissileConfig.requirePower()) {
            if (this.energy.getAmountAsLong() < recipe.energyPerTick()) {
                this.stop(Status.NO_POWER);
                return;
            }
            this.energy.set(this.energy.getAmountAsInt() - recipe.energyPerTick());
        }
        this.status = Status.WORKING;
        this.setLit(true);
        if (++this.progress >= recipe.ticks()) {
            this.craft(recipe, input, result);
            this.progress = 0;
        }
        this.setChanged();
    }

    private void stop(Status status) {
        this.setLit(false);
        // With too little power it works every few ticks: that is still working, only slowly.
        if (status != Status.NO_POWER || !this.isWorking()) {
            this.status = status;
        }
    }

    private boolean fits(ItemStack result) {
        ItemStack output = this.items.get(this.outputSlot());
        return output.isEmpty()
                || ItemStack.isSameItemSameComponents(output, result) && output.getCount() + result.getCount() <= output.getMaxStackSize();
    }

    private void craft(MachineRecipe recipe, MachineRecipeInput input, ItemStack result) {
        int[] claimed = recipe.claim(input, this.chosenRecipe() != null);
        if (claimed == null) {
            return;
        }
        for (int i = 0; i < recipe.inputs().size(); i++) {
            int needed = recipe.inputs().get(i).count();
            for (int slot = 0; slot < claimed.length && needed > 0; slot++) {
                if (claimed[slot] == i) {
                    ItemStack stack = this.items.get(slot);
                    int taken = Math.min(needed, stack.getCount());
                    stack.shrink(taken);
                    needed -= taken;
                    if (stack.isEmpty()) {
                        this.items.set(slot, ItemStack.EMPTY);
                    }
                }
            }
        }
        ItemStack output = this.items.get(this.outputSlot());
        if (output.isEmpty()) {
            this.items.set(this.outputSlot(), result);
        } else {
            output.grow(result.getCount());
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot >= this.machine.inputCount()) {
            return false;
        }
        RecipeHolder<MachineRecipe> chosen = this.chosenRecipe();
        int ingredient = chosen == null ? -1 : chosen.value().inputFor(stack);
        if (chosen != null && ingredient < 0) {
            return false;
        }
        for (int other = 0; other < this.machine.inputCount(); other++) {
            ItemStack there = this.items.get(other);
            // With a chosen recipe, each of its ingredients gets one slot, even if different items will do.
            if (other != slot && !there.isEmpty()
                    && (ItemStack.isSameItemSameComponents(there, stack) || chosen != null && chosen.value().inputFor(there) == ingredient)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        if (side == Direction.DOWN) {
            return new int[] { this.outputSlot() };
        }
        int[] inputs = new int[this.machine.inputCount()];
        for (int i = 0; i < inputs.length; i++) {
            inputs[i] = i;
        }
        return inputs;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == this.outputSlot();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Progress", this.progress);
        output.storeNullable("Recipe", Recipe.KEY_CODEC, this.chosen);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.progress = input.getIntOr("Progress", 0);
        this.chosen = input.read("Recipe", Recipe.KEY_CODEC).orElse(null);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container." + FusionFactions.MODID + "." + this.machine.id());
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return menu(this.machine, containerId, inventory, this, this.data, ContainerLevelAccess.create(this.level, this.worldPosition));
    }

    public static MachineMenu clientMenu(Machine machine, int containerId, Inventory inventory) {
        return menu(machine, containerId, inventory, new SimpleContainer(machine.inputCount() + 1), new SimpleContainerData(DATA_COUNT),
                ContainerLevelAccess.NULL);
    }

    private static MachineMenu menu(Machine machine, int containerId, Inventory inventory, Container container, ContainerData data,
            ContainerLevelAccess access) {
        return new MachineMenu(ModMenuTypes.machine(machine), containerId, inventory, container, data, access, ModBlocks.machine(machine), machine.slots());
    }

    public static Status status(MachineMenu menu) {
        Status[] values = Status.values();
        return values[Math.clamp(menu.data(3), 0, values.length - 1)];
    }
}
