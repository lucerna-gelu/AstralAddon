package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BottledStarsWave extends EntityVisualFX {

    public static final EffectTemplate<BottledStarsWave> TEMPLATE = new EffectTemplate<>(
            RenderTypesAA.QUADS_DEPTH, true, BottledStarsWave::new);

    private static final int DURATION = 15;
    private static final float EXPANSION_TICKS = 6.0F;
    private static final double MAX_RADIUS = BottledStarsHandler.SHOCKWAVE_RADIUS;
    private static final int DEFAULT_RGB = 0xEFFAFF;

    private double maxRadius = MAX_RADIUS;
    private int rgb = DEFAULT_RGB;

    private BottledStarsWave(Vector3 center) {
        super(center);

        double extent = MAX_RADIUS + 1.0D;
        this.setRenderBox(new AABB(-extent, 0.0D, -extent, extent, 2.0D, extent));
        this.updateBoundingBox();
        this.setMaxAge(DURATION);
    }

    static void spawn(Vec3 center) {
        spawn(center, MAX_RADIUS, DEFAULT_RGB);
    }

    public static void spawn(Vec3 center, double radius) {
        spawn(center, radius, DEFAULT_RGB);
    }

    public static void spawn(Vec3 center, double radius, int rgb) {
        BottledStarsWave wave = EffectHelper.of(TEMPLATE).spawn(new Vector3(center));
        wave.maxRadius = Math.max(1.5D, radius);
        wave.rgb = rgb & 0xFFFFFF;
        double extent = wave.maxRadius + 1.0D;
        wave.setRenderBox(new AABB(-extent, 0.0D, -extent, extent, 2.0D, extent));
        wave.updateBoundingBox();
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        float age = this.getAge() + partialTick;
        float progress = Mth.clamp(age / EXPANSION_TICKS, 0.0F, 1.0F);
        float fade = 1.0F - Mth.clamp((age - 2.0F) / (DURATION - 2.0F), 0.0F, 1.0F);
        fade *= fade;
        double scale = this.maxRadius / MAX_RADIUS;
        double minScale = Math.min(1.0D, scale);
        double radius = Mth.lerp(progress * (2.0F - progress), 0.85D * minScale, this.maxRadius);
        double wake = Math.max(0.0D, radius - 2.15D * minScale);
        double shoulder = Math.max(0.0D, radius - 0.52D * minScale);
        double outer = radius + 0.65D * minScale;
        double crestH = 0.37D * Mth.clamp(scale, 0.78D, 1.0D);
        double curtainH = 1.20D * Mth.clamp(scale, 0.78D, 1.0D);
        double curtainRadius = Math.max(0.0D, radius - 0.28D * minScale);
        Vec3 center = this.getPos().toVector3d().subtract(camera.getPosition());
        StarlightDrawUtil.drawImpactWaveRing(vertices, center, radius, wake, shoulder, outer,
                crestH, curtainH, curtainRadius, this.rgb, 0.95F * fade);
    }
}
