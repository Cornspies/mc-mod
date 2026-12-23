package com.cornspies.fusionfactions.client;

import java.util.ArrayList;
import java.util.List;

import com.cornspies.fusionfactions.weapon.WeaponItem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// Ammo counter next to the hotbar while a weapon is held (DESIGN.md §4.2).
public final class AmmoHud {
    private static final int COLOR = 0xFFFFFFFF;
    private static final int COLOR_EMPTY = 0xFFFF5555;
    // Just beside the hotbar, which is 182 pixels wide and centered.
    private static final int OFFSET_X = 98;
    private static final int OFFSET_Y = 15;
    private static final int LINE_HEIGHT = 10;
    private static final int GAP = 6;

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.gui.hud.isHidden() || player.isSpectator()) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof WeaponItem weapon)) {
            return;
        }
        int ammo = WeaponItem.getAmmo(stack);
        List<Component> parts = new ArrayList<>();
        parts.add(Component.translatable("hud.fusionfactions.ammo", ammo, weapon.stats(stack).magazineSize()));
        if (WeaponItem.isReloading(stack)) {
            parts.add(Component.translatable("hud.fusionfactions.reloading"));
        } else if (!player.hasInfiniteMaterials()) {
            parts.add(Component.translatable("hud.fusionfactions.ammo.spare", weapon.countAmmo(player)));
        }
        int color = ammo > 0 ? COLOR : COLOR_EMPTY;
        int middle = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() - OFFSET_Y;
        // Right of the hotbar, or left of it if a left-handed player's off-hand slot is on the right.
        boolean left = player.getMainArm() == HumanoidArm.LEFT && !player.getOffhandItem().isEmpty();
        int width = parts.stream().mapToInt(minecraft.font::width).sum() + GAP * (parts.size() - 1);
        if (width <= middle - OFFSET_X) {
            int x = left ? middle - OFFSET_X - width : middle + OFFSET_X;
            for (Component part : parts) {
                graphics.text(minecraft.font, part, x, y, color, true);
                x += minecraft.font.width(part) + GAP;
            }
            return;
        }
        // Too little room in a small window: one above the other.
        y -= LINE_HEIGHT * (parts.size() - 1) / 2;
        for (Component part : parts) {
            graphics.text(minecraft.font, part, left ? middle - OFFSET_X - minecraft.font.width(part) : middle + OFFSET_X, y, color, true);
            y += LINE_HEIGHT;
        }
    }

    private AmmoHud() {
    }
}
