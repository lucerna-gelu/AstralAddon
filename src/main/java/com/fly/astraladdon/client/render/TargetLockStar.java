package com.fly.astraladdon.client.render;

import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class TargetLockStar {
    private static final double RADIUS_PER_BLOCK = 0.021;
    private static final RenderType LOCK = PixelStar.renderType("target_lock_star", true,
            StellarManaSky.FOUR_POINT_STAR, Blending.ADDITIVE_ALPHA);

    private TargetLockStar() {}

    public static void render(MultiBufferSource.BufferSource buffers, Camera camera, LivingEntity target,
                              float partial, float pulse, int tint, float scale) {
        float alpha = Mth.lerp(pulse, 0.50F, 1.0F);
        float flare = Mth.clamp((pulse - 0.35F) / 0.65F, 0F, 1F);
        Vec3 center = target.getBoundingBox().getCenter().add(
                (target.xOld - target.getX()) * (1.0 - partial),
                (target.yOld - target.getY()) * (1.0 - partial),
                (target.zOld - target.getZ()) * (1.0 - partial));
        Vec3 offset = center.subtract(camera.getPosition());
        var look = camera.getLookVector();
        double depth = offset.x * look.x() + offset.y * look.y() + offset.z * look.z();
        if (depth <= 0.05) return;
        double radius = depth * RADIUS_PER_BLOCK * scale;
        Vector3 relative = new Vector3(offset);
        float uv = 2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR;
        var vertices = buffers.getBuffer(LOCK);
        PixelStar.draw(vertices, camera, relative, radius * 1.95, (Math.round(185 * alpha) << 24) | tint, uv);
        PixelStar.draw(vertices, camera, relative, radius * 1.15, (Math.round(255 * alpha) << 24) | tint, uv);
        PixelStar.draw(vertices, camera, relative, radius * 0.78, (Math.round(255 * alpha) << 24) | 0xFFFFFF, uv);
        if (flare > 0.05F) {
            PixelStar.draw(vertices, camera, relative, radius * 1.35, (Math.round(220 * flare) << 24) | 0xFFFFFF, uv);
        }
        buffers.endBatch(LOCK);
    }
}
