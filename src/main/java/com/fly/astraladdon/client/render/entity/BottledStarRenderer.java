package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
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
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

public final class BottledStarRenderer extends EntityRenderer<BottledStarProjectile> {
    private static final ResourceLocation TEXTURE = AstralAddon.key("textures/effect/stellar_star.png");
    private static final RenderType STAR_ADDITIVE = RenderType.create("astraladdon:bottled_star",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEXTURE)
                    .disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    public BottledStarRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(STAR_ADDITIVE);
    }

    @Override
    public ResourceLocation getTextureLocation(BottledStarProjectile star) {
        return TEXTURE;
    }

    @Override
    public void render(BottledStarProjectile star, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        poses.pushPose();
        poses.mulPose(entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose pose = poses.last();
        var vertices = buffers.getBuffer(STAR_ADDITIVE);
        vertex(vertices, pose, -0.22F, -0.22F, 0, 1);
        vertex(vertices, pose, 0.22F, -0.22F, 1, 1);
        vertex(vertices, pose, 0.22F, 0.22F, 1, 0);
        vertex(vertices, pose, -0.22F, 0.22F, 0, 0);
        poses.popPose();
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v) {
        vertices.addVertex(pose, x, y, 0).setUv(u, v).setColor(0xFFFFFFFF);
    }
}
