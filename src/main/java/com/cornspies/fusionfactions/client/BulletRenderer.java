package com.cornspies.fusionfactions.client;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.weapon.BulletEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Draws a bullet as a small pellet in the guns' fusion cyan, like a paintball, and nothing else (owner, 2026-11-07): a
// quad that faces the camera, with a round, shaded texture (tools/bullet_texture.py), at full brightness so pellets
// show at night too.
public class BulletRenderer extends EntityRenderer<BulletEntity, BulletRenderer.State> {
    private static final Identifier TEXTURE = FusionFactions.id("textures/entity/bullet.png");
    private static final RenderType RENDER_TYPE = RenderTypes.entityTranslucent(TEXTURE);
    // Diameter in blocks: half the bullet's hitbox (owner, 2026-11-07). Hits still use the full hitbox.
    private static final float SIZE = 0.0625F;
    // Bullets start inside the shooter's head, so a pellet closer to the camera than this isn't drawn. Closer than
    // FULL_SIZE_DISTANCE it is drawn smaller, so one passing the camera never fills much of the view.
    private static final double MIN_DISTANCE = 1.0;
    private static final double FULL_SIZE_DISTANCE = 4.0;
    // In first person, the shooter's own pellets start at the gun's muzzle, beside and below the eyes they really fly
    // from, and join their true path over the first CONVERGE_DISTANCE blocks. Not while aiming down sights, when the
    // gun is in the middle of the view.
    private static final double MUZZLE_SIDE = 0.25;
    private static final double MUZZLE_DOWN = 0.12;
    private static final double CONVERGE_DISTANCE = 6.0;

    public static class State extends EntityRenderState {
        // Where the pellet's middle is drawn, relative to the entity's position.
        Vec3 offset = Vec3.ZERO;
    }

    public BulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected int getBlockLightLevel(BulletEntity entity, BlockPos blockPos) {
        return 15;
    }

    @Override
    public void extractRenderState(BulletEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.offset = new Vec3(0.0, state.boundingBoxHeight / 2.0, 0.0).add(muzzleOffset(entity, state, partialTicks));
    }

    private static Vec3 muzzleOffset(BulletEntity bullet, State state, float partialTicks) {
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 origin = bullet.origin();
        if (origin == null || !minecraft.options.getCameraType().isFirstPerson() || !(bullet.getOwner() instanceof Player shooter)
                || shooter != minecraft.getCameraEntity()) {
            return Vec3.ZERO;
        }
        double travelled = new Vec3(state.x, state.y, state.z).distanceTo(origin);
        double share = Math.max(0.0, 1.0 - travelled / CONVERGE_DISTANCE) * (1.0 - WeaponAim.progress(partialTicks));
        if (share <= 0.0) {
            return Vec3.ZERO;
        }
        double side = shooter.getMainArm() == HumanoidArm.RIGHT ? MUZZLE_SIDE : -MUZZLE_SIDE;
        Vec3 right = Vec3.directionFromRotation(0.0F, shooter.getYRot(partialTicks) + 90.0F);
        return right.scale(side * share).add(0.0, -MUZZLE_DOWN * share, 0.0);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        double distance = new Vec3(state.x, state.y, state.z).add(state.offset).distanceTo(camera.pos);
        if (distance < MIN_DISTANCE) {
            return;
        }
        float size = SIZE * (float) Math.min(1.0, distance / FULL_SIZE_DISTANCE);
        poseStack.pushPose();
        poseStack.translate(state.offset.x, state.offset.y, state.offset.z);
        poseStack.rotate(camera.orientation);
        poseStack.scale(size, size, size);
        submitNodeCollector.submitCustomGeometry(poseStack, RENDER_TYPE, (pose, buffer) -> quad(pose, buffer, state.lightCoords, -1));
        if (state.outlineColor != 0 && RENDER_TYPE.outline().isPresent()) {
            submitNodeCollector.submitCustomGeometry(poseStack, RENDER_TYPE.outline().get(),
                    (pose, buffer) -> quad(pose, buffer, state.lightCoords, state.outlineColor));
        }
        poseStack.popPose();
        super.submit(state, poseStack, submitNodeCollector, camera);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int light, int color) {
        vertex(buffer, pose, light, color, -0.5F, -0.5F, 0.0F, 1.0F);
        vertex(buffer, pose, light, color, 0.5F, -0.5F, 1.0F, 1.0F);
        vertex(buffer, pose, light, color, 0.5F, 0.5F, 1.0F, 0.0F);
        vertex(buffer, pose, light, color, -0.5F, 0.5F, 0.0F, 0.0F);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int light, int color, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0.0F)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
