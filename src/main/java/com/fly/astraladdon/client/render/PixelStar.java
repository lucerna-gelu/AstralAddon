package com.fly.astraladdon.client.render;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class PixelStar {

    public static final ResourceLocation TEXTURE = StellarManaSky.FOUR_POINT_STAR;
    public static final float UV_EXTENT = 2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR;

    public static RenderType renderType(String name, boolean throughWalls) {
        return renderType(name, throughWalls, TEXTURE, Blending.ADDITIVE_ALPHA);
    }

    public static RenderType renderType(String name, boolean throughWalls, ResourceLocation texture) {
        return renderType(name, throughWalls, texture, Blending.ALPHA);
    }

    public static RenderType renderType(String name, boolean throughWalls, ResourceLocation texture, Blending blending) {
        return RenderTypesAA.positionTexColor(name, texture, 2048, throughWalls, blending, true);
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint) {
        draw(vertices, camera, center, radius, tint, UV_EXTENT, 0F);
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint, float uvExtent) {
        draw(vertices, camera, center, radius, tint, uvExtent, 0F);
    }

    public static void draw(VertexConsumer vertices, Camera camera, Vector3 center, double radius, int tint, float uvExtent,
                            float rotation) {
        double x = radius * Math.cos(rotation);
        double y = radius * Math.sin(rotation);
        Vector3 side = new Vector3(x, y, 0).rotate(camera.rotation());
        Vector3 up = new Vector3(-y, x, 0).rotate(camera.rotation());
        center.copy().subtract(side).add(up).drawPos(vertices).setUv(0F, 0F).setColor(tint);
        center.copy().subtract(side).subtract(up).drawPos(vertices).setUv(0F, uvExtent).setColor(tint);
        center.copy().add(side).subtract(up).drawPos(vertices).setUv(uvExtent, uvExtent).setColor(tint);
        center.copy().add(side).add(up).drawPos(vertices).setUv(uvExtent, 0F).setColor(tint);
    }

    public static void draw(VertexConsumer vertices, Vec3 right, Vec3 up, double cx, double cy, double cz,
                            double radius, int tint, float rotation) {
        draw(vertices, right, up, cx, cy, cz, radius, tint, UV_EXTENT, rotation);
    }

    public static void draw(VertexConsumer vertices, Vec3 right, Vec3 up, double cx, double cy, double cz,
                            double radius, int tint, float uvExtent, float rotation) {
        double cos = radius * Math.cos(rotation);
        double sin = radius * Math.sin(rotation);
        double sx = right.x * cos + up.x * sin;
        double sy = right.y * cos + up.y * sin;
        double sz = right.z * cos + up.z * sin;
        double ux = -right.x * sin + up.x * cos;
        double uy = -right.y * sin + up.y * cos;
        double uz = -right.z * sin + up.z * cos;
        vertices.addVertex((float) (cx - sx + ux), (float) (cy - sy + uy), (float) (cz - sz + uz)).setUv(0F, 0F).setColor(tint);
        vertices.addVertex((float) (cx - sx - ux), (float) (cy - sy - uy), (float) (cz - sz - uz)).setUv(0F, uvExtent).setColor(tint);
        vertices.addVertex((float) (cx + sx - ux), (float) (cy + sy - uy), (float) (cz + sz - uz)).setUv(uvExtent, uvExtent).setColor(tint);
        vertices.addVertex((float) (cx + sx + ux), (float) (cy + sy + uy), (float) (cz + sz + uz)).setUv(uvExtent, 0F).setColor(tint);
    }
}
