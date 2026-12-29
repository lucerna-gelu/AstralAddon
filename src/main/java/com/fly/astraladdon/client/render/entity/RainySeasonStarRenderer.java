package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.client.effect.RainySeasonEffects;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.common.entity.RainySeasonStarProjectile;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import java.util.ArrayList;
import java.util.List;

public final class RainySeasonStarRenderer extends EntityRenderer<RainySeasonStarProjectile> {
    private static final RenderType TAIL = RenderType.create("astraladdon:rainy_season_star_tail",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    // Pure additive blending on clean white-alpha textures so the star blazes brighter than its tail with zero grey cast.
    private static final RenderType STAR_ADDITIVE = RenderType.create("astraladdon:rainy_season_star_glyph",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(StellarManaSky.FOUR_POINT_STAR)
                    .disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    public RainySeasonStarRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(TAIL);
        event.registerRenderBuffer(STAR_ADDITIVE);
    }

    @Override
    public ResourceLocation getTextureLocation(RainySeasonStarProjectile star) {
        return StellarManaSky.FOUR_POINT_STAR;
    }

    @Override
    public boolean shouldRender(RainySeasonStarProjectile star, Frustum frustum, double camX, double camY, double camZ) {
        return star.distanceToSqr(camX, camY, camZ) < 320 * 320;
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
        poses.translate(0, 0.16, 0);

        if (falling && star.trail.size() > 1) {
            renderTail(star, here, poses, buffers.getBuffer(TAIL));
            if (star.lastSparkleTick != star.tickCount) {
                star.lastSparkleTick = star.tickCount;
                RainySeasonEffects.spawnFallingStarSparkles(star.level(), star.trail);
            }
        }

        poses.mulPose(entityRenderDispatcher.cameraOrientation());

        // Additive luminous halos
        var orb = buffers.getBuffer(RadianceBoltRenderer.ORB_ADDITIVE);
        drawQuad(orb, poses.last(), 2.4F * size, 1F, argb(0.45F, 0x8BE8FF));
        drawQuad(orb, poses.last(), 1.45F * size, 1F, argb(0.80F, 0xFFE89E));
        drawQuad(orb, poses.last(), 0.72F * size, 1F, argb(0.95F, 0xFFFFFF));

        // Additive crisp 4-point star glyph stacked so the core burns pure radiant white-gold
        poses.mulPose(Axis.ZP.rotationDegrees(time * (falling ? 20F : 9F)));
        var starBuf = buffers.getBuffer(STAR_ADDITIVE);
        float uv = 2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR;
        drawQuad(starBuf, poses.last(), 1.95F * size, uv, argb(0.95F, 0xFFE58F));
        drawQuad(starBuf, poses.last(), 1.38F * size, uv, argb(1F, 0xFFFFFF));
        drawQuad(starBuf, poses.last(), 1.02F * size, uv, argb(1F, 0xFFFFFF));

        // Subtle 45-degree inner white flare
        poses.mulPose(Axis.ZP.rotationDegrees(45F));
        drawQuad(starBuf, poses.last(), 0.74F * size, uv, argb(0.88F, 0xFFFDF5));
        poses.popPose();
    }

    private void renderTail(RainySeasonStarProjectile star, Vec3 here, PoseStack poses, VertexConsumer vertices) {
        Vec3 camera = entityRenderDispatcher.camera.getPosition();
        List<Vec3> points = new ArrayList<>(star.trail.size() + 1);
        points.add(here);
        for (Vec3 p : star.trail) {
            Vec3 lifted = p.add(0, 0.16, 0);
            if (lifted.distanceToSqr(points.getLast()) > 1.0E-4) points.add(lifted);
        }
        if (points.size() < 2) return;
        PoseStack.Pose pose = poses.last();
        int count = points.size();
        for (int i = 0; i < count - 1; i++) {
            float t0 = i / (float) (count - 1);
            float t1 = (i + 1) / (float) (count - 1);
            Vec3 a = points.get(i);
            Vec3 b = points.get(i + 1);
            ribbon(vertices, pose, camera, here, a, b, 0.95F * (1F - t0), 0.95F * (1F - t1),
                    0.30F * (1F - t0), 0.30F * (1F - t1), 0x8BE8FF);
            ribbon(vertices, pose, camera, here, a, b, 0.56F * (1F - t0), 0.56F * (1F - t1),
                    0.58F * (1F - t0), 0.58F * (1F - t1), 0xFFE58F);
            ribbon(vertices, pose, camera, here, a, b, 0.23F * (1F - t0), 0.23F * (1F - t1),
                    0.86F * (1F - t0) * (1F - t0), 0.86F * (1F - t1) * (1F - t1), 0xFFFFFF);
        }
    }

    private static void ribbon(VertexConsumer vertices, PoseStack.Pose pose, Vec3 camera, Vec3 origin,
                               Vec3 a, Vec3 b, float widthA, float widthB, float alphaA, float alphaB, int rgb) {
        Vec3 dir = b.subtract(a);
        Vec3 toCam = camera.subtract(a);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 ra = a.subtract(origin);
        Vec3 rb = b.subtract(origin);
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float bl = (rgb & 0xFF) / 255F;
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 sa = side.scale(widthA * sign);
            Vec3 sb = side.scale(widthB * sign);
            vertices.addVertex(pose, (float) ra.x, (float) ra.y, (float) ra.z).setColor(r, g, bl, alphaA);
            vertices.addVertex(pose, (float) rb.x, (float) rb.y, (float) rb.z).setColor(r, g, bl, alphaB);
            vertices.addVertex(pose, (float) (rb.x + sb.x), (float) (rb.y + sb.y), (float) (rb.z + sb.z)).setColor(r, g, bl, 0F);
            vertices.addVertex(pose, (float) (ra.x + sa.x), (float) (ra.y + sa.y), (float) (ra.z + sa.z)).setColor(r, g, bl, 0F);
        }
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(Mth.clamp(alpha, 0F, 1F) * 255) << 24 | rgb;
    }

    private static void drawQuad(VertexConsumer vertices, PoseStack.Pose pose, float radius, float uvMax, int argb) {
        vertices.addVertex(pose, -radius, -radius, 0F).setUv(0F, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, -radius, 0F).setUv(uvMax, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, radius, 0F).setUv(uvMax, 0F).setColor(argb);
        vertices.addVertex(pose, -radius, radius, 0F).setUv(0F, 0F).setColor(argb);
    }
}
