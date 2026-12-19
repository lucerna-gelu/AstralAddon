package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.RadianceBoltProjectile;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class RadianceBoltRenderer extends EntityRenderer<RadianceBoltProjectile> {
    public static final ResourceLocation GLOW = AstralAddon.key("textures/effect/radiance_orb.png");

    // Pure additive blending so the orb always adds pure white brilliance instead of darkening/greying the backdrop.
    public static final RenderType ORB_ADDITIVE = RenderType.create("astraladdon:radiance_bolt_orb",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(GLOW)
                    .disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    public RadianceBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(RadianceBoltProjectile bolt) {
        return GLOW;
    }

    @Override
    public void render(RadianceBoltProjectile bolt, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        float time = bolt.tickCount + partialTick;
        float radius = bolt.flying() ? 0.225F + 0.024F * Mth.sin(time * 0.9F)
                : Mth.lerp(Mth.clamp(time / RadianceBoltProjectile.GATHER_TICKS, 0F, 1F), 0.055F, 0.225F);
        poses.pushPose();
        poses.mulPose(entityRenderDispatcher.cameraOrientation());
        var vertices = buffers.getBuffer(ORB_ADDITIVE);
        // Stacked pure-white additive glow: wide soft bloom + radiant inner core.
        draw(vertices, poses.last(), radius * 1.85F, 0x9EFFFFFF);
        draw(vertices, poses.last(), radius * 1.15F, 0xFFFFFFFF);
        draw(vertices, poses.last(), radius * 0.78F, 0xFFFFFFFF);
        poses.popPose();
    }

    private static void draw(VertexConsumer vertices, PoseStack.Pose pose, float radius, int color) {
        vertices.addVertex(pose, -radius, -radius, 0F).setUv(0F, 1F).setColor(color);
        vertices.addVertex(pose, radius, -radius, 0F).setUv(1F, 1F).setColor(color);
        vertices.addVertex(pose, radius, radius, 0F).setUv(1F, 0F).setColor(color);
        vertices.addVertex(pose, -radius, radius, 0F).setUv(0F, 0F).setColor(color);
    }
}
