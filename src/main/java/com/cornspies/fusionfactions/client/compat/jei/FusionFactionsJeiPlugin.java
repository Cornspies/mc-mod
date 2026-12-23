package com.cornspies.fusionfactions.client.compat.jei;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.client.ClientMachineRecipes;
import com.cornspies.fusionfactions.client.ProcessingMachineScreen;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.MachineRecipe;
import com.cornspies.fusionfactions.power.MachineMenu;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.registry.ModMenuTypes;
import com.cornspies.fusionfactions.registry.ModRecipes;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeHolder;

// JEI support, loaded by JEI only when it is installed (it finds the @JeiPlugin annotation); nothing else references
// these classes. Shows the machine recipes in one category per machine, the machines as their catalysts, a "show
// recipes" area on each machine's progress arrow, and a transfer button that moves the inputs into the machine. Leaves out
// the machines that nobody can build any more; JEI shows what Mekanism's machines make of our materials by itself.
@JeiPlugin
public class FusionFactionsJeiPlugin implements IModPlugin {
    private static final Identifier UID = FusionFactions.id("jei_plugin");
    private static final int PLAYER_INVENTORY_SLOTS = 36;

    private static final List<Machine> MACHINES = Stream.of(Machine.values()).filter(machine -> !machine.isRetired()).toList();

    private final Map<Machine, IRecipeHolderType<MachineRecipe>> types = new EnumMap<>(Machine.class);

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    private IRecipeHolderType<MachineRecipe> type(Machine machine) {
        return this.types.computeIfAbsent(machine, m -> IRecipeHolderType.create(ModRecipes.type(m)));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        for (Machine machine : MACHINES) {
            registration.addRecipeCategories(MachineRecipeCategory.create(machine, this.type(machine), registration.getJeiHelpers().getGuiHelper()));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        for (Machine machine : MACHINES) {
            registration.addRecipes(this.type(machine), ClientMachineRecipes.of(machine));
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (Machine machine : MACHINES) {
            registration.addCraftingStation(this.type(machine), ModItems.machine(machine));
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // All machines share one screen class, so the area depends on the screen's machine.
        registration.addGuiContainerHandler(ProcessingMachineScreen.class, new IGuiContainerHandler<ProcessingMachineScreen>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(ProcessingMachineScreen screen, double mouseX, double mouseY) {
                Machine machine = screen.machine();
                return screen.isChoosing() || machine.isRetired() ? List.of() : List.of(IGuiClickableArea.createBasic(machine.arrowX(), machine.arrowY(), ProcessingMachineScreen.ARROW_WIDTH,
                        ProcessingMachineScreen.ARROW_HEIGHT, FusionFactionsJeiPlugin.this.type(machine)));
            }
        });
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        // Menu slots: the machine's inputs, its output, then the player's inventory.
        IRecipeTransferHandlerHelper helper = registration.getTransferHelper();
        for (Machine machine : MACHINES) {
            int inputs = machine.inputCount();
            IRecipeTransferHandler<MachineMenu, RecipeHolder<MachineRecipe>> basic = helper.createUnregisteredRecipeTransferHandler(
                    helper.createBasicRecipeTransferInfo(MachineMenu.class, ModMenuTypes.machine(machine), this.type(machine), 0, inputs, inputs + 1,
                            PLAYER_INVENTORY_SLOTS));
            registration.addRecipeTransferHandler(new TransferHandler(machine, basic), this.type(machine));
        }
    }

    // JEI's own transfer. A machine that is set to another recipe (D87) is set to this one, or it would only sit there.
    private record TransferHandler(Machine machine, IRecipeTransferHandler<MachineMenu, RecipeHolder<MachineRecipe>> basic)
            implements IRecipeTransferHandler<MachineMenu, RecipeHolder<MachineRecipe>> {
        @Override
        public Class<? extends MachineMenu> getContainerClass() {
            return this.basic.getContainerClass();
        }

        @Override
        public Optional<MenuType<MachineMenu>> getMenuType() {
            return this.basic.getMenuType();
        }

        @Override
        public IRecipeType<RecipeHolder<MachineRecipe>> getRecipeType() {
            return this.basic.getRecipeType();
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(IRecipeTransferContext<RecipeHolder<MachineRecipe>, MachineMenu> context, boolean doTransfer) {
            IRecipeTransferError error = this.basic.transferRecipe(context, doTransfer);
            if (doTransfer && error == null) {
                ProcessingMachineScreen.chooseInstead(context.getContainer(), this.machine, context.getRecipe());
            }
            return error;
        }
    }
}
