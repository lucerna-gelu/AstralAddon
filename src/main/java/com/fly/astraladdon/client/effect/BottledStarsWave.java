package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BottledStarsWave extends EntityVisualFX {
    private static final int SEGMENTS = 96;
    private static final int DURATION = 15;
    private static final float EXPANSION_TICKS = 6F;
    private static final double MAX_RADIUS = BottledStarsHandler.SHOCKWAVE_RADIUS;
    private static final Vec3[] DIRECTIONS = new Vec3[SEGMENTS];
    private double maxRadius = MAX_RADIUS;

    public static final EffectTemplate<BottledStarsWave> TEMPLATE = new EffectTemplate<>(
            RenderType.create("astraladdon:bottled_stars_wave", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 16384, false, false,
                    RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                            .disableTexture().disableDepthMask().disableCull()
                            .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build()),
            true, BottledStarsWave::new);

    static {
        for (int i = 0; i < SEGMENTS; i++) {
            double angle = i * Math.TAU / SEGMENTS;
            DIRECTIONS[i] = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        }
    }

    private BottledStarsWave(Vector3 center) {
        super(center);
        double extent = MAX_RADIUS + 1;
        setRenderBox(new AABB(-extent, 0, -extent, extent, 2, extent));
        updateBoundingBox();
        setMaxAge(DURATION);
    }

    static void spawn(Vec3 center) {
        spawn(center, MAX_RADIUS);
    }

    public static void spawn(Vec3 center, double radius) {
        BottledStarsWave wave = EffectHelper.of(TEMPLATE).spawn(new Vector3(center));
        wave.maxRadius = Math.max(1.5, radius);
        double extent = wave.maxRadius + 1.0;
        wave.setRenderBox(new AABB(-extent, 0, -extent, extent, 2, extent));
        wave.updateBoundingBox();
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        float age = getAge() + partialTick;
        float progress = Mth.clamp(age / EXPANSION_TICKS, 0F, 1F);
        float fade = 1F - Mth.clamp((age - 2F) / (DURATION - 2F), 0F, 1F);
        fade *= fade;
        double scale = maxRadius / MAX_RADIUS;
        double radius = Mth.lerp(progress * (2F - progress), 0.85 * Math.min(1.0, scale), maxRadius);
        double wake = Math.max(0, radius - 2.15 * Math.min(1.0, scale));
        double shoulder = Math.max(0, radius - 0.52 * Math.min(1.0, scale));
        double crestH = 0.37 * Mth.clamp(scale, 0.78, 1.0);
        double curtainH = 1.20 * Mth.clamp(scale, 0.78, 1.0);
        Vec3 center = getPos().toVector3d().subtract(camera.getPosition());

        for (int i = 0; i < SEGMENTS; i++) {
            Vec3 from = DIRECTIONS[i];
            Vec3 to = DIRECTIONS[(i + 1) % SEGMENTS];
            strip(vertices, center, from, to, wake, 0.15, 0F, shoulder, 0.16, 0.32F * fade);
            strip(vertices, center, from, to, shoulder, 0.16, 0.32F * fade, radius, crestH, 0.95F * fade);
            strip(vertices, center, from, to, radius, crestH, 0.95F * fade, radius + 0.65 * Math.min(1.0, scale), 0.20, 0F);
            strip(vertices, center, from, to, radius, crestH, 0.72F * fade, radius - 0.28 * Math.min(1.0, scale), curtainH, 0F);
        }
    }

    private static void strip(VertexConsumer vertices, Vec3 center, Vec3 from, Vec3 to,
                              double innerRadius, double innerHeight, float innerAlpha,
                              double outerRadius, double outerHeight, float outerAlpha) {
        vertex(vertices, center, from, innerRadius, innerHeight, innerAlpha);
        vertex(vertices, center, to, innerRadius, innerHeight, innerAlpha);
        vertex(vertices, center, to, outerRadius, outerHeight, outerAlpha);
        vertex(vertices, center, from, outerRadius, outerHeight, outerAlpha);
    }

    private static void vertex(VertexConsumer vertices, Vec3 center, Vec3 direction, double radius, double height, float alpha) {
        vertices.addVertex((float) (center.x + direction.x * radius), (float) (center.y + height),
                (float) (center.z + direction.z * radius)).setColor(0.94F, 0.98F, 1F, alpha);
    }
}
