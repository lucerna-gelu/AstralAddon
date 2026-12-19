package com.fly.astraladdon.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

public final class StarRainTrail {
    public static final RenderType GEOMETRY = RenderType.create("astraladdon:rainy_season_geometry",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 32768, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private StarRainTrail() {}

    public static void draw(VertexConsumer vertices, Vec3 head, Vec3 cameraRight, Vec3 direction,
                            float radius, float length, int color, float alpha) {
        draw(vertices, head, cameraRight, direction, radius, length, color, alpha, true);
    }

    public static void draw(VertexConsumer vertices, Vec3 head, Vec3 cameraRight, Vec3 direction,
                            float radius, float length, int color, float alpha, boolean taperWidth) {
        Vec3 side = cameraRight.subtract(direction.scale(cameraRight.dot(direction)));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 outer = side.scale(radius * 0.52);
        Vec3 inner = side.scale(radius * 0.22);
        strip(vertices, head, head.subtract(direction.scale(length)), outer, taperWidth ? Vec3.ZERO : outer,
                color, 0.56F * alpha, 0F);
        strip(vertices, head, head.subtract(direction.scale(length * 0.45)), inner, taperWidth ? Vec3.ZERO : inner,
                0xFFFFFF, 0.72F * alpha, 0F);
    }

    public static void strip(VertexConsumer vertices, Vec3 head, Vec3 tail, Vec3 headSide, Vec3 tailSide,
                             int color, float headAlpha, float tailAlpha) {
        float r = ((color >> 16) & 0xFF) / 255F;
        float g = ((color >> 8) & 0xFF) / 255F;
        float b = (color & 0xFF) / 255F;
        vertex(vertices, head.subtract(headSide)).setColor(r, g, b, headAlpha);
        vertex(vertices, head.add(headSide)).setColor(r, g, b, headAlpha);
        vertex(vertices, tail.add(tailSide)).setColor(r, g, b, tailAlpha);
        vertex(vertices, tail.subtract(tailSide)).setColor(r, g, b, tailAlpha);
    }

    private static VertexConsumer vertex(VertexConsumer vertices, Vec3 position) {
        return vertices.addVertex((float) position.x, (float) position.y, (float) position.z);
    }
}
