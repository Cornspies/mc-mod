package com.cornspies.fusionfactions.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.missile.InterceptorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

// Draws the interceptor's head on its base (D80, models from tools/machine_models.py): a yoke that turns around, the pod
// of launch tubes that tilts in it, and in every loaded tube the tip of its rocket.
public class InterceptorRenderer implements BlockEntityRenderer<InterceptorBlockEntity, InterceptorRenderer.State> {
    public static final StandaloneModelKey<BlockStateModelPart> YOKE = key("interceptor_yoke");
    public static final StandaloneModelKey<BlockStateModelPart> POD = key("interceptor_pod");
    public static final StandaloneModelKey<BlockStateModelPart> TIP = key("interceptor_tip");
    private static final int VIEW_DISTANCE = 128;
    // The tubes' distance from each other, in blocks. The tip's model is in the first one.
    private static final float TUBE_SPACING = 4.0F / 16.0F;

    public static class State extends BlockEntityRenderState {
        float yaw;
        float tilt;
        int tubes;
    }

    public InterceptorRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static StandaloneModelKey<BlockStateModelPart> key(String name) {
        return new StandaloneModelKey<>(() -> FusionFactions.MODID + ":block/" + name);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(InterceptorBlockEntity interceptor, State state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(interceptor, state, partialTicks, cameraPosition, breakProgress);
        state.yaw = interceptor.yaw(partialTicks);
        state.tilt = interceptor.tilt(partialTicks);
        state.tubes = interceptor.tubes();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        float pivot = (float) InterceptorBlockEntity.PIVOT_HEIGHT;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.rotateDegrees(Axis.YP, state.yaw);
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        submit(YOKE, state, poseStack, submitNodeCollector);
        // The pod points up (+y); tilted, it points towards +z, which the yaw turned towards the missile.
        poseStack.translate(0.5F, pivot, 0.5F);
        poseStack.rotateDegrees(Axis.XP, state.tilt);
        poseStack.translate(-0.5F, -pivot, -0.5F);
        submit(POD, state, poseStack, submitNodeCollector);
        for (int tube = 0; tube < state.tubes; tube++) {
            poseStack.pushPose();
            poseStack.translate(tube % 2 * TUBE_SPACING, 0.0F, tube / 2 * TUBE_SPACING);
            submit(TIP, state, poseStack, submitNodeCollector);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private static void submit(StandaloneModelKey<BlockStateModelPart> key, State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {
        BlockStateModelPart model = Minecraft.getInstance().getModelManager().getStandaloneModel(key);
        if (model != null) {
            submitNodeCollector.submitBlockModel(poseStack, Sheets.cutoutBlockItemSheet(), List.of(model), BlockModelRenderState.EMPTY_TINTS,
                    state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(InterceptorBlockEntity interceptor) {
        return new AABB(interceptor.getBlockPos()).inflate(0.5);
    }
}
