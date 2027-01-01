package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.StarlightArrowEffects;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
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
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

public class StarlightArrowRenderer extends EntityRenderer<StarlightArrowProjectile> {

    public static final ResourceLocation SWORD_STAR = AstralAddon.key("textures/entity/starlight_arrow_star.png");

    // 32x64 texture: 1px symmetric spine sits at column 15 (15.5/32), crossguard at y=45 (45.5/64).
    private static final float U_MAX = 31.0F / 32.0F;
    private static final float CORE_V = 45.5F / 64.0F;
    private static final float ASPECT = 0.50F;

    private static final RenderType SWORD_ADDITIVE = RenderType.create("astraladdon:starlight_arrow_sword",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(SWORD_STAR)
                    .disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    private static final RenderType CORE_STAR_ADDITIVE = RenderTypesAA.ENTITY_PIXEL_STAR_DEPTH;

    public StarlightArrowRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(SWORD_ADDITIVE);
    }

    @Override
    public ResourceLocation getTextureLocation(StarlightArrowProjectile arrow) {
        return SWORD_STAR;
    }

    @Override
    protected int getBlockLightLevel(StarlightArrowProjectile arrow, BlockPos pos) {
        return 15;
    }

    @Override
    public boolean shouldRender(StarlightArrowProjectile arrow, Frustum frustum, double camX, double camY, double camZ) {
        return arrow.distanceToSqr(camX, camY, camZ) < 192.0 * 192.0 && super.shouldRender(arrow, frustum, camX, camY, camZ);
    }

    @Override
    public void render(StarlightArrowProjectile arrow, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        boolean falling = arrow.falling();
        boolean embedded = arrow.embedded();
        int tint = falling ? StarlightArrowEffects.RAIN_TINT : StarlightArrowEffects.FOCUS_TINT;

        float xRot = Mth.lerp(partialTick, arrow.xRotO, arrow.getXRot());
        float yRot = Mth.rotLerp(partialTick, arrow.yRotO, arrow.getYRot());
        float shake = arrow.shakeTime - partialTick;
        if (shake > 0F) {
            xRot += -Mth.sin(shake * 3.0F) * shake * 0.65F;
        }
        Vec3 dir = Vec3.directionFromRotation(-xRot, -yRot);
        if (dir.lengthSqr() < 1.0E-6) {
            dir = new Vec3(0.0, 0.0, 1.0);
        } else {
            dir = dir.normalize();
        }

        float time = arrow.tickCount + partialTick;
        float pulse = embedded ? 0.93F + 0.07F * Mth.sin(time * 0.16F + arrow.getId()) : 1.0F;
        float length = (falling ? 1.04F : 1.24F) * (embedded ? 0.90F : 1.0F) * pulse;
        float halfWidth = length * ASPECT * 0.5F;

        float tipOffset = embedded ? 0.10F : 0.18F;
        Vec3 coreOffset = dir.scale(tipOffset - length * CORE_V);

        Vec3 worldPos = new Vec3(
                Mth.lerp(partialTick, arrow.xo, arrow.getX()),
                Mth.lerp(partialTick, arrow.yo, arrow.getY()),
                Mth.lerp(partialTick, arrow.zo, arrow.getZ()));
        Vec3 toCam = this.entityRenderDispatcher.camera.getPosition().subtract(worldPos.add(coreOffset));
        double distSqr = toCam.lengthSqr();
        Vec3 viewDir = distSqr > 1.0E-6 ? toCam.scale(1.0 / Math.sqrt(distSqr)) : new Vec3(0.0, 1.0, 0.0);

        double alignment = Math.abs(dir.dot(viewDir));
        Vec3 rawSide = dir.cross(viewDir);
        double sideLenSqr = rawSide.lengthSqr();
        // Fade the axial plane when looking nearly down the blade axis to avoid thin-edge artifacts.
        float axialFade = sideLenSqr > 1.0E-5 ? Mth.clamp((1.0F - (float) alignment) / 0.12F, 0F, 1F) : 0F;

        poses.pushPose();
        if (axialFade > 0.01F) {
            Vec3 side = rawSide.scale(1.0 / Math.sqrt(sideLenSqr));
            PoseStack.Pose pose = poses.last();
            VertexConsumer swordVertices = buffers.getBuffer(SWORD_ADDITIVE);

            drawAxialSword(swordVertices, pose, dir, side, tipOffset + 0.05F, length * 1.12F, halfWidth * 1.24F,
                    argb(0.46F * axialFade, tint));
            drawAxialSword(swordVertices, pose, dir, side, tipOffset, length, halfWidth,
                    argb(0.90F * axialFade, tint));
            drawAxialSword(swordVertices, pose, dir, side, tipOffset - 0.02F, length * 0.94F, halfWidth * 0.80F,
                    argb(0.94F * axialFade, 0xFFFFFF));
        }

        // Crossguard billboard covers head-on viewing angles where the axial plane fades out.
        poses.translate(coreOffset.x, coreOffset.y, coreOffset.z);
        poses.mulPose(this.entityRenderDispatcher.cameraOrientation());

        float headOnBoost = 1.0F + 0.35F * Mth.clamp(((float) alignment - 0.80F) / 0.20F, 0F, 1F);
        float orbRadius = (falling ? 0.17F : 0.21F) * pulse * headOnBoost;
        VertexConsumer orbVertices = buffers.getBuffer(RadianceBoltRenderer.ORB_ADDITIVE);
        PoseStack.Pose corePose = poses.last();
        drawBillboardQuad(orbVertices, corePose, orbRadius * 1.55F, 1F, argb(0.36F, tint));
        drawBillboardQuad(orbVertices, corePose, orbRadius * 0.82F, 1F, argb(0.68F, 0xFFFFFF));

        float coreStarAlpha = Mth.lerp(1.0F - axialFade, 0.34F, 0.92F);
        float coreStarRadius = (falling ? 0.16F : 0.20F) * pulse * headOnBoost;
        float uv = PixelStar.UV_EXTENT;
        poses.mulPose(Axis.ZP.rotationDegrees(embedded ? time * 1.6F : 45F));
        VertexConsumer starVertices = buffers.getBuffer(CORE_STAR_ADDITIVE);
        PoseStack.Pose glintPose = poses.last();
        StarlightDrawUtil.addBillboardQuad(starVertices, glintPose, coreStarRadius * 1.25F, uv, StarlightDrawUtil.color(tint, coreStarAlpha * 0.75F));
        StarlightDrawUtil.addBillboardQuad(starVertices, glintPose, coreStarRadius * 0.82F, uv, StarlightDrawUtil.color(0xFFFFFF, coreStarAlpha));

        poses.popPose();
    }

    private static void drawAxialSword(VertexConsumer vertices, PoseStack.Pose pose, Vec3 dir, Vec3 side,
                                       float tipOffset, float length, float halfWidth, int argb) {
        Vec3 tip = dir.scale(tipOffset);
        Vec3 tail = dir.scale(tipOffset - length);
        Vec3 halfVec = side.scale(halfWidth);

        Vec3 topLeft = tip.subtract(halfVec);
        Vec3 topRight = tip.add(halfVec);
        Vec3 botRight = tail.add(halfVec);
        Vec3 botLeft = tail.subtract(halfVec);

        vertices.addVertex(pose, (float) botLeft.x, (float) botLeft.y, (float) botLeft.z).setUv(0F, 1F).setColor(argb);
        vertices.addVertex(pose, (float) botRight.x, (float) botRight.y, (float) botRight.z).setUv(U_MAX, 1F).setColor(argb);
        vertices.addVertex(pose, (float) topRight.x, (float) topRight.y, (float) topRight.z).setUv(U_MAX, 0F).setColor(argb);
        vertices.addVertex(pose, (float) topLeft.x, (float) topLeft.y, (float) topLeft.z).setUv(0F, 0F).setColor(argb);
    }

    private static void drawBillboardQuad(VertexConsumer vertices, PoseStack.Pose pose,
                                          float radius, float uvMax, int argb) {
        vertices.addVertex(pose, -radius, -radius, 0F).setUv(0F, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, -radius, 0F).setUv(uvMax, uvMax).setColor(argb);
        vertices.addVertex(pose, radius, radius, 0F).setUv(uvMax, 0F).setColor(argb);
        vertices.addVertex(pose, -radius, radius, 0F).setUv(0F, 0F).setColor(argb);
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(Mth.clamp(alpha, 0F, 1F) * 255) << 24 | (rgb & 0xFFFFFF);
    }
}
