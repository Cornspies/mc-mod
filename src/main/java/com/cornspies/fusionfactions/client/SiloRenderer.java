package com.cornspies.fusionfactions.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.missile.MissileEntity;
import com.cornspies.fusionfactions.missile.MissileItem;
import com.cornspies.fusionfactions.missile.SiloHatchBlockEntity;
import com.cornspies.fusionfactions.missile.SiloStructure;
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
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

// Draws what moves in a complete silo (D79): the two doors over the whole top of it, which swing open to the west and
// east for a launch, and the missile that stands in the shaft below them.
public class SiloRenderer implements BlockEntityRenderer<SiloHatchBlockEntity, SiloRenderer.State> {
    // The western door, closed, around the hatch's block; the eastern one is the same turned around (tools/silo_textures.py).
    public static final StandaloneModelKey<BlockStateModelPart> DOOR = new StandaloneModelKey<>(() -> FusionFactions.MODID + ":block/silo/door");
    private static final float OPEN_ANGLE = 105.0F;
    private static final int VIEW_DISTANCE = 192;
    // The floor of the shaft, below the bottom of the hatch's block.
    private static final float FLOOR = -(SiloStructure.DEPTH - 1);

    public static class State extends BlockEntityRenderState {
        boolean formed;
        float doors;
        float lift;
        final ItemStackRenderState missile = new ItemStackRenderState();
    }

    private final ItemModelResolver itemModelResolver;

    public SiloRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SiloHatchBlockEntity hatch, State state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(hatch, state, partialTicks, cameraPosition, breakProgress);
        state.formed = hatch.getBlockState().getValue(SiloStructure.FORMED);
        state.doors = hatch.doors(partialTicks);
        state.lift = hatch.lift(partialTicks);
        MissileItem missile = hatch.missile();
        state.missile.clear();
        // Closed doors hide it.
        if (missile != null && state.doors > 0.0F) {
            MissileRenderer.resolve(this.itemModelResolver, state.missile, missile, hatch.getLevel());
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        if (!state.formed) {
            return;
        }
        if (!state.missile.isEmpty()) {
            // The next missile of a salvo rises out of the floor.
            float sunk = (1.0F - state.lift) * MissileRenderer.length(MissileEntity.PAD_SCALE);
            MissileRenderer.submitStanding(state.missile, MissileEntity.PAD_SCALE, 0.5F, FLOOR - sunk, 0.5F, poseStack, submitNodeCollector, state.lightCoords);
        }
        BlockStateModelPart door = Minecraft.getInstance().getModelManager().getStandaloneModel(DOOR);
        if (door == null) {
            return;
        }
        float angle = OPEN_ANGLE * state.doors * state.doors * (3.0F - 2.0F * state.doors);
        for (int side = 0; side < 2; side++) {
            poseStack.pushPose();
            poseStack.translate(0.5F, 0.0F, 0.5F);
            poseStack.rotateDegrees(Axis.YP, side * 180.0F);
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            // Around the hinge along its outer edge.
            poseStack.translate(-1.0F, 1.0F, 0.0F);
            poseStack.rotateDegrees(Axis.ZP, angle);
            poseStack.translate(1.0F, -1.0F, 0.0F);
            submitNodeCollector.submitBlockModel(poseStack, Sheets.cutoutBlockItemSheet(), List.of(door), BlockModelRenderState.EMPTY_TINTS,
                    state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(SiloHatchBlockEntity hatch) {
        return new AABB(hatch.getBlockPos()).inflate(Mth.ceil(MissileRenderer.length(MissileEntity.PAD_SCALE)));
    }
}
