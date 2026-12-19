package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public final class PixelStar {
    public static final ResourceLocation TEXTURE = AstralAddon.key("textures/effect/stellar_star_white.png");

    private PixelStar() {}

    public static RenderType renderType(String name, boolean throughWalls) {
        return renderType(name, throughWalls, TEXTURE);
    }

    public static RenderType renderType(String name, boolean throughWalls, ResourceLocation texture) {
        return renderType(name, throughWalls, texture, Blending.ALPHA);
    }

    public static RenderType renderType(String name, boolean throughWalls, ResourceLocation texture, Blending blending) {
        var state = RenderTypeBuilder.builder()
                .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                .atlasTexture(texture)
                .blend(blending)
                .disableDepthMask()
                .disableCull()
                .particleShaderTarget();
        if (throughWalls) state.disableDepth();
        return RenderType.create(AstralAddon.key(name).toString(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 2048, false, false, state.build());
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint) {
        draw(vertices, camera, center, radius, tint, 1F);
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint, float uvExtent) {
        draw(vertices, camera, center, radius, tint, uvExtent, 0F);
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint, float uvExtent,
                            float rotation) {
        double x = radius * Math.cos(rotation);
        double y = radius * Math.sin(rotation);
        var side = new Vector3(x, y, 0).rotate(camera.rotation());
        var up = new Vector3(-y, x, 0).rotate(camera.rotation());
        center.copy().subtract(side).add(up).drawPos(vertices).setUv(0, 0).setColor(tint);
        center.copy().subtract(side).subtract(up).drawPos(vertices).setUv(0, uvExtent).setColor(tint);
        center.copy().add(side).subtract(up).drawPos(vertices).setUv(uvExtent, uvExtent).setColor(tint);
        center.copy().add(side).add(up).drawPos(vertices).setUv(uvExtent, 0).setColor(tint);
    }

    /** Zero-allocation fast billboard quad using precomputed camera right/up basis vectors. */
    public static void draw(VertexConsumer vertices, Vec3 right, Vec3 up, double cx, double cy, double cz,
                            double radius, int tint, float uvExtent, float rotation) {
        double c = radius * Math.cos(rotation);
        double s = radius * Math.sin(rotation);
        double sx = right.x * c + up.x * s;
        double sy = right.y * c + up.y * s;
        double sz = right.z * c + up.z * s;
        double ux = -right.x * s + up.x * c;
        double uy = -right.y * s + up.y * c;
        double uz = -right.z * s + up.z * c;
        vertices.addVertex((float) (cx - sx + ux), (float) (cy - sy + uy), (float) (cz - sz + uz)).setUv(0, 0).setColor(tint);
        vertices.addVertex((float) (cx - sx - ux), (float) (cy - sy - uy), (float) (cz - sz - uz)).setUv(0, uvExtent).setColor(tint);
        vertices.addVertex((float) (cx + sx - ux), (float) (cy + sy - uy), (float) (cz + sz - uz)).setUv(uvExtent, uvExtent).setColor(tint);
        vertices.addVertex((float) (cx + sx + ux), (float) (cy + sy + uy), (float) (cz + sz + uz)).setUv(uvExtent, 0).setColor(tint);
    }
}
