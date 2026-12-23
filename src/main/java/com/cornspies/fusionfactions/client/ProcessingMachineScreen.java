package com.cornspies.fusionfactions.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.industry.MachineRecipe;
import com.cornspies.fusionfactions.industry.ProcessingMachineBlockEntity;
import com.cornspies.fusionfactions.power.MachineMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.narration.GroupNarration;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

// Screen of a processing machine (crusher, chemical mixer, circuit fabricator, assembler): the arrow between inputs
// and output fills as the recipe progresses. Hovering it shows the state, which the assembler has no readout for.
// Where players can choose a recipe (D87), a button under the arrow shows the chosen one and opens the list of all of
// them, which takes the place of the machine's slots until something is chosen.
public class ProcessingMachineScreen extends MachineScreen {
    public static final int ARROW_WIDTH = 22;
    public static final int ARROW_HEIGHT = 16;
    private static final int CAPACITY = 50_000;
    private static final int CHOSEN = 5;
    // The recipe list: its position in the screen, and three rows of eight like the slots it covers.
    private static final int LIST_X = 8;
    private static final int LIST_Y = 17;
    private static final int LIST_WIDTH = 143;
    private static final int LIST_HEIGHT = 3 * RecipeButton.HEIGHT;
    private static final int LIST_COLUMNS = 8;
    private static final AbstractScrollArea.ScrollbarSettings SCROLLBAR = new AbstractScrollArea.ScrollbarSettings(
            Identifier.withDefaultNamespace("container/stonecutter/scroller"),
            Identifier.withDefaultNamespace("container/stonecutter/scroller_disabled"), null, 12, 15, RecipeButton.HEIGHT, false);

    private final Machine machine;
    private @Nullable RecipeButton choiceButton;
    private int shownChoice;
    private @Nullable ScrollableLayout list;
    private boolean closeOnRelease;

    public ProcessingMachineScreen(Machine machine, MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, machine.id());
        this.machine = machine;
    }

    public Machine machine() {
        return this.machine;
    }

    public boolean isChoosing() {
        return this.list != null;
    }

    // Runs again when the window's size changes.
    @Override
    protected void init() {
        super.init();
        if (this.machine.hasRecipeChoice()) {
            boolean choosing = this.isChoosing();
            this.list = null;
            this.choiceButton = null;
            if (choosing) {
                this.openList();
            } else {
                this.showChoice();
            }
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.choiceButton != null && this.shownChoice != this.menu.data(CHOSEN)) {
            this.showChoice();
        }
    }

    // The button with the chosen recipe.
    private void showChoice() {
        if (this.choiceButton != null) {
            this.removeWidget(this.choiceButton);
        }
        this.shownChoice = this.menu.data(CHOSEN);
        MachineRecipe recipe = this.chosenRecipe();
        this.choiceButton = this.addRenderableWidget(new RecipeButton(this.leftPos + this.machine.arrowX() + 3, this.topPos + this.machine.arrowY() + 19,
                recipe == null ? ItemStack.EMPTY : recipe.result().create(), Component.translatable("fusionfactions.machine.choose"), () -> false,
                () -> this.describe(recipe, true), this::openList));
    }

    private @Nullable MachineRecipe chosenRecipe() {
        int chosen = this.menu.data(CHOSEN);
        List<RecipeHolder<MachineRecipe>> recipes = ClientMachineRecipes.of(this.machine);
        return chosen <= ProcessingMachineBlockEntity.ANY_RECIPE || chosen > recipes.size() ? null : recipes.get(chosen - 1).value();
    }

    private void openList() {
        if (this.choiceButton != null) {
            this.removeWidget(this.choiceButton);
            this.choiceButton = null;
        }
        GridLayout grid = new GridLayout();
        GridLayout.RowHelper rows = grid.createRowHelper(LIST_COLUMNS);
        rows.addChild(this.listButton(ProcessingMachineBlockEntity.ANY_RECIPE, null));
        List<RecipeHolder<MachineRecipe>> recipes = ClientMachineRecipes.of(this.machine);
        for (int i = 0; i < recipes.size(); i++) {
            rows.addChild(this.listButton(i + 1, recipes.get(i).value()));
        }
        this.list = new ScrollableLayout(this.minecraft, grid, LIST_HEIGHT, SCROLLBAR, 3, ScrollableLayout.ReserveStrategy.RIGHT,
                GroupNarration.grid(LIST_COLUMNS, "narration.group_navigation.usage.recipe"));
        this.list.setPosition(this.leftPos + LIST_X, this.topPos + LIST_Y);
        this.list.setMinWidth(LIST_COLUMNS * RecipeButton.WIDTH);
        this.list.setMinHeight(LIST_HEIGHT);
        this.list.arrangeElements();
        this.list.visitWidgets(this::addRenderableWidget);
        this.list.setTabGroup(BETWEEN_INPUT_OUTPUT_TAB_GROUP);
        this.list.allowTabNavigationInside(false);
        this.showSlots(false);
    }

    private RecipeButton listButton(int number, @Nullable MachineRecipe recipe) {
        ItemStack result = recipe == null ? ItemStack.EMPTY : recipe.result().create();
        return new RecipeButton(0, 0, result, recipe == null ? Component.translatable("fusionfactions.machine.any_recipe") : result.getHoverName(),
                () -> this.menu.data(CHOSEN) == number, () -> this.describe(recipe, false), () -> {
                    choose(this.menu, number);
                    if (this.minecraft.getLastInputType().isMouse()) {
                        this.closeOnRelease = true;
                    } else {
                        this.closeList();
                    }
                });
    }

    // Closing the list during the click would show the slots under it again, and the same click would go to one of them.
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = super.mouseReleased(event);
        if (this.closeOnRelease) {
            this.closeOnRelease = false;
            this.closeList();
        }
        return handled;
    }

    private void closeList() {
        if (this.list != null) {
            this.list.visitWidgets(this::removeWidget);
            this.list = null;
            this.showSlots(true);
            this.showChoice();
        }
    }

    // A group of slots takes the mouse even if all of its slots are hidden, so clicks on the list over it would get lost.
    private void showSlots(boolean shown) {
        this.menu.showSlots(shown);
        for (GuiEventListener child : this.children()) {
            if (child instanceof SlotGroup group) {
                group.active = group.children().stream().anyMatch(widget -> widget.slot().isActive());
            }
        }
    }

    private static void choose(MachineMenu menu, int number) {
        Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, number);
    }

    // A recipe viewer has put this recipe's ingredients into a machine: if it is set to another recipe, it's set to this one.
    public static void chooseInstead(MachineMenu menu, Machine machine, RecipeHolder<MachineRecipe> recipe) {
        int chosen = menu.data(CHOSEN);
        int number = ClientMachineRecipes.of(machine).indexOf(recipe) + 1;
        if (machine.hasRecipeChoice() && chosen != ProcessingMachineBlockEntity.ANY_RECIPE && number > 0 && number != chosen) {
            choose(menu, number);
        }
    }

    // What a recipe makes and needs. On the machine's button, what it is missing is red.
    private Component describe(@Nullable MachineRecipe recipe, boolean chosen) {
        MutableComponent text = Component.empty();
        if (recipe == null) {
            text.append(Component.translatable("fusionfactions.machine.any_recipe"));
            text.append("\n").append(Component.translatable("fusionfactions.machine.any_recipe.description").withStyle(ChatFormatting.GRAY));
        } else {
            text.append(recipe.result().create().getHoverName());
            for (SizedIngredient input : recipe.inputs()) {
                int there = 0;
                for (int slot = 0; slot < this.machine.inputCount(); slot++) {
                    ItemStack stack = this.menu.getSlot(slot).getItem();
                    there += input.ingredient().test(stack) ? stack.getCount() : 0;
                }
                text.append("\n").append(Component.translatable("fusionfactions.machine.ingredient", input.count(), ClientMachineRecipes.example(input).getHoverName())
                        .withStyle(chosen && there < input.count() ? ChatFormatting.RED : ChatFormatting.GRAY));
            }
        }
        if (chosen) {
            text.append("\n").append(Component.translatable("fusionfactions.machine.choose").withStyle(ChatFormatting.YELLOW));
        }
        return text;
    }

    // Escape closes the list first.
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.isChoosing() && event.isEscape()) {
            this.closeList();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        if (this.isChoosing()) {
            // Covers the machine's slots and the readout.
            int x = this.leftPos + LIST_X;
            int y = this.topPos + LIST_Y;
            graphics.fill(x - 2, y - 2, x + LIST_WIDTH + 2, y + LIST_HEIGHT + 2, 0xFFC6C6C6);
            graphics.fill(x - 1, y - 1, x + LIST_WIDTH, y + LIST_HEIGHT, 0xFF373737);
            graphics.fill(x, y, x + LIST_WIDTH + 1, y + LIST_HEIGHT + 1, 0xFFFFFFFF);
            graphics.fill(x, y, x + LIST_WIDTH, y + LIST_HEIGHT, 0xFF8B8B8B);
            return;
        }
        int total = this.menu.data(1);
        int width = total <= 0 ? 0 : Math.round(ARROW_WIDTH * Math.clamp(this.menu.data(0) / (float) total, 0.0F, 1.0F));
        if (width > 0) {
            graphics.blit(GuiPipeline.TEXTURED, this.background, this.leftPos + this.machine.arrowX(), this.topPos + this.machine.arrowY(), 176.0F, 0.0F,
                    width, ARROW_HEIGHT, 256, 256);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        if (!this.isChoosing() && this.isHovering(this.machine.arrowX(), this.machine.arrowY(), ARROW_WIDTH, ARROW_HEIGHT, graphics.mouseX(), graphics.mouseY())) {
            List<Component> text = new ArrayList<>();
            for (Line line : this.lines()) {
                text.add(line.text());
            }
            graphics.setComponentTooltipForNextFrame(this.font, text, graphics.mouseX(), graphics.mouseY());
        }
    }

    @Override
    protected boolean hasReadout() {
        return this.machine.hasReadout() && !this.isChoosing();
    }

    @Override
    protected int energyPerMille() {
        return this.menu.data(2);
    }

    @Override
    protected int capacity() {
        return CAPACITY;
    }

    @Override
    protected List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        switch (ProcessingMachineBlockEntity.status(this.menu)) {
            case IDLE -> lines.add(new Line(Component.translatable(this.menu.data(CHOSEN) == ProcessingMachineBlockEntity.ANY_RECIPE
                    ? "fusionfactions.machine.idle" : "fusionfactions.machine.waiting"), DIM));
            case NO_POWER -> lines.add(new Line(Component.translatable("fusionfactions.machine.no_power"), WARNING));
            case OUTPUT_FULL -> lines.add(new Line(Component.translatable("fusionfactions.machine.output_full"), WARNING));
            case SHUT_DOWN -> lines.add(shutDown(this.menu.data(6)));
            case WORKING -> {
                lines.add(new Line(Component.translatable("fusionfactions.machine.working"), TEXT));
                lines.add(new Line(Component.translatable("fusionfactions.machine.rate", this.menu.data(4)), TEXT));
            }
        }
        int total = this.menu.data(1);
        if (total > 0 && this.menu.data(0) > 0) {
            lines.add(new Line(Component.translatable("fusionfactions.machine.progress", 100 * this.menu.data(0) / total), TEXT));
        }
        return lines;
    }
}
