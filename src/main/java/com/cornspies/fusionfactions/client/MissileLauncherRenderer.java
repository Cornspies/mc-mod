package com.cornspies.fusionfactions.client;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.missile.MissileEntity;
import com.cornspies.fusionfactions.missile.MissileItem;
import com.cornspies.fusionfactions.missile.MissileLauncherBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Draws the missile a launcher is loaded with, standing on top of it.
public class MissileLauncherRenderer implements BlockEntityRenderer<MissileLauncherBlockEntity, MissileLauncherRenderer.State> {
    private static final int VIEW_DISTANCE = 128;

    public static class State extends BlockEntityRenderState {
        final ItemStackRenderState missile = new ItemStackRenderState();
    }

    private final ItemModelResolver itemModelResolver;

    public MissileLauncherRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MissileLauncherBlockEntity launcher, State state, float partialTicks, Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(launcher, state, partialTicks, cameraPosition, breakProgress);
        state.missile.clear();
        MissileItem missile = launcher.shown();
        if (missile != null && launcher.getLevel() != null) {
            MissileRenderer.resolve(this.itemModelResolver, state.missile, missile, launcher.getLevel());
            // It's dark inside the launcher.
            state.lightCoords = LightCoordsUtil.getLightCoords(launcher.getLevel(), launcher.getBlockPos().above());
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        if (!state.missile.isEmpty()) {
            MissileRenderer.submitStanding(state.missile, MissileEntity.PAD_SCALE, 0.5F, 1.0F, 0.5F, poseStack, submitNodeCollector, state.lightCoords);
        }
    }

    @Override
    public int getViewDistance() {
        return VIEW_DISTANCE;
    }

    @Override
    public AABB getRenderBoundingBox(MissileLauncherBlockEntity launcher) {
        return new AABB(launcher.getBlockPos()).expandTowards(0.0, MissileRenderer.length(MissileEntity.PAD_SCALE), 0.0);
    }
}
