package com.cornspies.fusionfactions.client;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

// A button that shows what a machine builds (D87), in the look of vanilla's stonecutter recipes. An empty stack stands
// for "whatever fits".
class RecipeButton extends AbstractButton {
    static final int WIDTH = 16;
    static final int HEIGHT = 18;
    private static final WidgetSprites BUTTON_SPRITES = new WidgetSprites(
            Identifier.withDefaultNamespace("container/stonecutter/recipe_selected"),
            Identifier.withDefaultNamespace("container/stonecutter/recipe"),
            Identifier.withDefaultNamespace("container/stonecutter/recipe_selected"),
            Identifier.withDefaultNamespace("container/stonecutter/recipe_highlighted"));
    private static final Identifier ANY_RECIPE_SPRITE = FusionFactions.id("container/machine/any_recipe");

    private final ItemStack result;
    private final BooleanSupplier selected;
    private final Supplier<Component> description;
    private final Runnable action;

    RecipeButton(int x, int y, ItemStack result, Component name, BooleanSupplier selected, Supplier<Component> description, Runnable action) {
        super(x, y, WIDTH, HEIGHT, name);
        this.result = result;
        this.selected = selected;
        this.description = description;
        this.action = action;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        this.action.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        graphics.blitSprite(GuiPipeline.TEXTURED, BUTTON_SPRITES.get(this.selected.getAsBoolean(), this.isHighlighted()), this.getX(), this.getY(), WIDTH, HEIGHT);
        if (this.result.isEmpty()) {
            graphics.blitSprite(GuiPipeline.TEXTURED, ANY_RECIPE_SPRITE, this.getX(), this.getY() + 1, 16, 16);
        } else {
            graphics.item(this.result, this.getX(), this.getY() + 1);
            graphics.itemDecorations(Minecraft.getInstance().font, this.result, this.getX(), this.getY() + 1);
        }
    }

    // The ingredients that are missing change while the mouse rests on it.
    @Override
    protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor graphics) {
        if (this.isHovered() || this.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard()) {
            this.setTooltip(Tooltip.create(this.description.get()));
        }
        super.extractTooltipForNextRenderPass(graphics);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
