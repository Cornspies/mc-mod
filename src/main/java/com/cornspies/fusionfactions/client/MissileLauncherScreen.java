package com.cornspies.fusionfactions.client;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.missile.LaunchStatus;
import com.cornspies.fusionfactions.missile.MissileFlight;
import com.cornspies.fusionfactions.missile.MissileLauncherMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

// Missile launcher and silo screen (DESIGN.md §6.4, §6.8): missile and designator slots, a readout with the target, the
// distance and why the launcher can't fire (from the server), the power bar if power is required, and the
// launch button. The button only sends "launch pressed"; the server decides.
public class MissileLauncherScreen extends AbstractContainerScreen<MissileLauncherMenu> {
    private static final int LINE_HEIGHT = 9;
    private static final int MAX_LINES = 4;
    private static final int TEXT_COLOR = 0xFF7CE08F;
    private static final int TEXT_DIM = 0xFF4E8A5B;
    // Power bar left of the slots, drawn only when the server requires power.
    private static final int BAR_X = 9;

    // Where the parts of a screen are: the readout's text, the button and the power bar. Matches tools/missile_textures.py.
    private record Look(Identifier background, int height, int textX, int textY, int textWidth, int buttonX, int buttonY, int buttonWidth, int barY,
            int barHeight) {
        static Look of(MissileLauncherMenu.Layout layout) {
            return switch (layout) {
                case LAUNCHER -> new Look(background("missile_launcher"), 176, 53, 20, 113, 49, 60, 121, 18, 56);
                case SILO -> new Look(background("missile_silo"), 206, 29, 50, 137, 25, 91, 145, 20, 90);
            };
        }

        private static Identifier background(String name) {
            return FusionFactions.id("textures/gui/container/" + name + ".png");
        }
    }

    private final Look look;
    private Button launchButton;

    public MissileLauncherScreen(MissileLauncherMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, Look.of(menu.layout()).height);
        this.look = Look.of(menu.layout());
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        this.launchButton = this.addRenderableWidget(Button.builder(Component.translatable("container.fusionfactions.missile_launcher.launch"), button -> {
            if (this.menu.clickMenuButton(this.minecraft.player, MissileLauncherMenu.LAUNCH_BUTTON)) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, MissileLauncherMenu.LAUNCH_BUTTON);
            }
        }).bounds(this.leftPos + this.look.buttonX, this.topPos + this.look.buttonY, this.look.buttonWidth, 20).build());
        this.updateButton();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.updateButton();
    }

    private void updateButton() {
        // During a silo's countdown the button stops the launch.
        boolean counting = this.menu.status().check() == LaunchStatus.Check.COUNTDOWN;
        this.launchButton.active = counting || this.menu.status().isReady();
        this.launchButton.setMessage(Component.translatable(counting ? "container.fusionfactions.missile_launcher.abort"
                : "container.fusionfactions.missile_launcher.launch"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        graphics.blit(RenderPipelines.GUI_TEXTURED, this.look.background, this.leftPos, this.topPos, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);
        if (MissileConfig.requirePower()) {
            int x = this.leftPos + BAR_X;
            int top = this.topPos + this.look.barY;
            int bottom = top + this.look.barHeight;
            graphics.fill(x - 1, top - 1, x + 9, bottom + 1, 0xFF373737);
            graphics.fill(x, top, x + 8, bottom, 0xFF1A1A1A);
            graphics.fill(x, bottom - Math.round(this.look.barHeight * this.menu.energy()), x + 8, bottom, 0xFFE0402A);
        }
    }

    // Target, distance and status, one line after another, wrapped to the panel. The panel holds MAX_LINES lines;
    // if a long status needs the room, the distance goes first.
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        GlobalPos target = this.menu.target();
        FormattedCharSequence distanceLine = null;
        if (target == null) {
            add(lines, colors, Component.translatable("container.fusionfactions.missile_launcher.no_target"), TEXT_DIM);
        } else {
            BlockPos pos = target.pos();
            add(lines, colors, Component.translatable("container.fusionfactions.missile_launcher.target", pos.getX(), pos.getY(), pos.getZ()), TEXT_COLOR);
            int distance = (int) MissileFlight.horizontalDistance(this.menu.pos(), pos);
            OptionalInt range = this.menu.range();
            Component line = range.isPresent()
                    ? Component.translatable("container.fusionfactions.missile_launcher.distance_range", distance, range.getAsInt())
                    : Component.translatable("container.fusionfactions.missile_launcher.distance", distance);
            distanceLine = add(lines, colors, line, TEXT_COLOR).getFirst();
        }
        List<FormattedCharSequence> status = this.font.split(this.menu.status().message(), this.look.textWidth);
        if (distanceLine != null && lines.size() + status.size() > MAX_LINES) {
            int index = lines.indexOf(distanceLine);
            lines.remove(index);
            colors.remove(index);
        }
        for (FormattedCharSequence line : status) {
            lines.add(line);
            colors.add(TEXT_COLOR);
        }
        for (int i = 0; i < Math.min(lines.size(), MAX_LINES); i++) {
            graphics.text(this.font, lines.get(i), this.look.textX, this.look.textY + i * LINE_HEIGHT, colors.get(i), false);
        }
    }

    private List<FormattedCharSequence> add(List<FormattedCharSequence> lines, List<Integer> colors, Component text, int color) {
        List<FormattedCharSequence> split = this.font.split(text, this.look.textWidth);
        for (FormattedCharSequence line : split) {
            lines.add(line);
            colors.add(color);
        }
        return split;
    }
}
