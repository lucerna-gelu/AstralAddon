package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.client.effect.RainySeasonEffects;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.common.entity.RainySeasonStarProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class RainySeasonStarRenderer extends EntityRenderer<RainySeasonStarProjectile> {

    public RainySeasonStarRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(RainySeasonStarProjectile star) {
        return StellarManaSky.FOUR_POINT_STAR;
    }

    @Override
    public boolean shouldRender(RainySeasonStarProjectile star, Frustum frustum, double camX, double camY, double camZ) {
        return star.distanceToSqr(camX, camY, camZ) < 320.0 * 320.0;
    }

    @Override
    public void render(RainySeasonStarProjectile star, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        RainySeasonEffects.ensureFallingStarSound(star);
        float time = star.tickCount + partialTick;
        float form = Mth.clamp(time / RainySeasonStarProjectile.FORM_TICKS, 0F, 1F);
        float formEase = form * form * (3F - 2F * form);
        boolean falling = time >= RainySeasonStarProjectile.FORM_TICKS;
        float throb = falling ? 1F + 0.06F * Mth.sin(time * 2.2F)
                : 0.78F + 0.22F * Mth.sin(time * (0.6F + form * 1.6F)) * (1F - form) + 0.22F * form;
        float size = (0.36F + 0.90F * formEase) * throb;

        Vec3 here = new Vec3(Mth.lerp(partialTick, star.xo, star.getX()),
                Mth.lerp(partialTick, star.yo, star.getY()) + 0.16,
                Mth.lerp(partialTick, star.zo, star.getZ()));

        poses.pushPose();
        poses.translate(0.0, 0.16, 0.0);

        if (falling && star.trail.size() > 1) {
            this.renderTail(star, here, poses, buffers.getBuffer(RenderTypesAA.ENTITY_QUADS_DEPTH));
            if (star.lastSparkleTick != star.tickCount) {
                star.lastSparkleTick = star.tickCount;
                RainySeasonEffects.spawnFallingStarSparkles(star.level(), star.trail);
            }
        }

        poses.mulPose(this.entityRenderDispatcher.cameraOrientation());

        VertexConsumer orb = buffers.getBuffer(RadianceBoltRenderer.ORB_ADDITIVE);
        StarlightDrawUtil.addBillboardQuad(orb, poses.last(), 2.4F * size, 1F, StarlightDrawUtil.color(0x8BE8FF, 0.45F));
        StarlightDrawUtil.addBillboardQuad(orb, poses.last(), 1.45F * size, 1F, StarlightDrawUtil.color(0xFFE89E, 0.80F));
        StarlightDrawUtil.addBillboardQuad(orb, poses.last(), 0.72F * size, 1F, StarlightDrawUtil.color(0xFFFFFF, 0.95F));

        poses.mulPose(Axis.ZP.rotationDegrees(time * (falling ? 20F : 9F)));
        VertexConsumer starVertices = buffers.getBuffer(RenderTypesAA.ENTITY_PIXEL_STAR_DEPTH);
        float uv = PixelStar.UV_EXTENT;
        StarlightDrawUtil.addBillboardQuad(starVertices, poses.last(), 1.95F * size, uv, StarlightDrawUtil.color(0xFFE58F, 0.95F));
        StarlightDrawUtil.addBillboardQuad(starVertices, poses.last(), 1.38F * size, uv, StarlightDrawUtil.color(0xFFFFFF, 1F));
        StarlightDrawUtil.addBillboardQuad(starVertices, poses.last(), 1.02F * size, uv, StarlightDrawUtil.color(0xFFFFFF, 1F));

        poses.mulPose(Axis.ZP.rotationDegrees(45F));
        StarlightDrawUtil.addBillboardQuad(starVertices, poses.last(), 0.74F * size, uv, StarlightDrawUtil.color(0xFFFDF5, 0.88F));
        poses.popPose();
    }

    private void renderTail(RainySeasonStarProjectile star, Vec3 here, PoseStack poses, VertexConsumer vertices) {
        Vec3 camera = this.entityRenderDispatcher.camera.getPosition();
        List<Vec3> points = new ArrayList<>(star.trail.size() + 1);
        points.add(here);
        for (Vec3 point : star.trail) {
            Vec3 lifted = point.add(0.0, 0.16, 0.0);
            if (lifted.distanceToSqr(points.getLast()) > 1.0E-4) {
                points.add(lifted);
            }
        }
        if (points.size() < 2) return;
        PoseStack.Pose pose = poses.last();
        int count = points.size();
        for (int i = 0; i < count - 1; i++) {
            float startFrac = i / (float) (count - 1);
            float endFrac = (i + 1) / (float) (count - 1);
            Vec3 start = points.get(i);
            Vec3 end = points.get(i + 1);
            ribbon(vertices, pose, camera, here, start, end, 0.95F * (1F - startFrac), 0.95F * (1F - endFrac),
                    0.30F * (1F - startFrac), 0.30F * (1F - endFrac), 0x8BE8FF);
            ribbon(vertices, pose, camera, here, start, end, 0.56F * (1F - startFrac), 0.56F * (1F - endFrac),
                    0.58F * (1F - startFrac), 0.58F * (1F - endFrac), 0xFFE58F);
            ribbon(vertices, pose, camera, here, start, end, 0.23F * (1F - startFrac), 0.23F * (1F - endFrac),
                    0.86F * (1F - startFrac) * (1F - startFrac), 0.86F * (1F - endFrac) * (1F - endFrac), 0xFFFFFF);
        }
    }

    private static void ribbon(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Vec3 origin,
                               Vec3 start, Vec3 end, float widthStart, float widthEnd,
                               float alphaStart, float alphaEnd, int rgb) {
        Vec3 dir = end.subtract(start);
        Vec3 toCam = camera.subtract(start);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0E-6) {
            side = new Vec3(1.0, 0.0, 0.0);
        }
        side = side.normalize();
        Vec3 relStart = start.subtract(origin);
        Vec3 relEnd = end.subtract(origin);
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 sideStart = side.scale(widthStart * sign);
            Vec3 sideEnd = side.scale(widthEnd * sign);
            vertices.addVertex(pose, (float) relStart.x, (float) relStart.y, (float) relStart.z).setColor(r, g, b, alphaStart);
            vertices.addVertex(pose, (float) relEnd.x, (float) relEnd.y, (float) relEnd.z).setColor(r, g, b, alphaEnd);
            vertices.addVertex(pose, (float) (relEnd.x + sideEnd.x), (float) (relEnd.y + sideEnd.y), (float) (relEnd.z + sideEnd.z)).setColor(r, g, b, 0F);
            vertices.addVertex(pose, (float) (relStart.x + sideStart.x), (float) (relStart.y + sideStart.y), (float) (relStart.z + sideStart.z)).setColor(r, g, b, 0F);
        }
    }
}
