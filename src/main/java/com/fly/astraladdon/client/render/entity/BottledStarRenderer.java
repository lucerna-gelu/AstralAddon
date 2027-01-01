package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class BottledStarRenderer extends EntityRenderer<BottledStarProjectile> {

    private static final int GLOW_COLOR = 0x8FD8FF;
    private static final double CORE_RADIUS = 0.145D;

    public BottledStarRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(BottledStarProjectile star) {
        return StellarManaSky.FOUR_POINT_STAR;
    }

    @Override
    public void render(BottledStarProjectile star, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        float time = star.tickCount + partialTick;
        float flare = 0.42F + 0.18F * Mth.sin(time * 0.45F + star.getId());
        poses.pushPose();
        poses.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poses.mulPose(Axis.ZP.rotationDegrees(time * 14F));
        VertexConsumer vertices = buffers.getBuffer(RenderTypesAA.ENTITY_TRIANGLES_DEPTH);
        ConstellationRenderer.star(vertices, poses.last(), CORE_RADIUS, GLOW_COLOR, 0.96F, flare);
        poses.popPose();
    }
}
