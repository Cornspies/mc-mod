package com.cornspies.fusionfactions.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.shop.ShopTerminalBlock;
import com.cornspies.fusionfactions.shop.ShopTerminalBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

// Writes the shop's title on the display of its terminal (D121), as large as it fits.
public class ShopTerminalRenderer implements BlockEntityRenderer<ShopTerminalBlockEntity, ShopTerminalRenderer.State> {
    // The display in tools/shop_textures.py, with a little room around the text, in blocks. Its middle is 10 pixels up.
    private static final float WIDTH = 11.0F / 16.0F;
    private static final float HEIGHT = 5.5F / 16.0F;
    private static final float MIDDLE = 10.0F / 16.0F;
    // How large a pixel of the text can be, largest first.
    private static final float[] SCALES = {1.0F / 48.0F, 1.0F / 64.0F, 1.0F / 80.0F, 1.0F / 96.0F, 1.0F / 128.0F};
    private static final int LINE_HEIGHT = 9;
    private static final int COLOR = 0xFF7CE08F;

    public static class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        List<FormattedCharSequence> lines = List.of();
        float scale;
    }

    private final Font font;

    public ShopTerminalRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ShopTerminalBlockEntity terminal, State state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(terminal, state, partialTicks, cameraPosition, breakProgress);
        state.facing = terminal.getBlockState().getValue(ShopTerminalBlock.FACING);
        state.lines = List.of();
        if (terminal.title().isBlank()) {
            return;
        }
        int longestWord = 0;
        for (String word : terminal.title().split(" ")) {
            longestWord = Math.max(longestWord, this.font.width(word));
        }
        for (float scale : SCALES) {
            int width = (int) (WIDTH / scale);
            state.scale = scale;
            state.lines = this.font.split(Component.literal(terminal.title()), width);
            if (longestWord <= width && state.lines.size() * LINE_HEIGHT * scale <= HEIGHT) {
                break;
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        if (state.lines.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, MIDDLE, 0.5F);
        poseStack.rotateDegrees(Axis.YP, -state.facing.toYRot());
        // Just in front of the block.
        poseStack.translate(0.0F, 0.0F, 0.502F);
        poseStack.scale(state.scale, -state.scale, state.scale);
        // The last pixel of a line is empty.
        float y = -(state.lines.size() * LINE_HEIGHT - 1) / 2.0F;
        for (FormattedCharSequence line : state.lines) {
            submitNodeCollector.submitText(poseStack, -this.font.width(line) / 2.0F, y, line, false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, COLOR, 0, 0);
            y += LINE_HEIGHT;
        }
        poseStack.popPose();
    }
}
