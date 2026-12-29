package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Deque;

public final class DroppedEquipmentRenderer {
    public static final int TRAIL_TICKS = 11;
    public static final int IMPACT_TICKS = 15;
    private static final int ARC_STEPS = 14;
    private static final int RIPPLE_STEPS = 10;
    private static final double MAX_TRAIL_LENGTH = 0.90;
    private static final double MIN_TRAIL_STEP_SQUARED = 1.0E-5;

    private static final RenderType LIGHT = type("dropped_equipment_light", VertexFormat.Mode.TRIANGLES);
    private static final RenderType RIBBONS = type("dropped_equipment_ribbons", VertexFormat.Mode.QUADS);

    private final ItemRenderer itemRenderer;
    private final MultiBufferSource.BufferSource buffers;
    private final Vec3 cameraPos;
    private final Vec3 right;
    private final Vec3 up;
    private final float partialTick;
    private final VertexConsumer lights;
    private final VertexConsumer ribbons;

    public DroppedEquipmentRenderer(ItemRenderer itemRenderer, Camera camera, MultiBufferSource.BufferSource buffers, float partialTick) {
        this.itemRenderer = itemRenderer;
        this.buffers = buffers;
        this.cameraPos = camera.getPosition();
        this.right = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        this.up = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        this.partialTick = partialTick;
        this.lights = buffers.getBuffer(LIGHT);
        this.ribbons = buffers.getBuffer(RIBBONS);
    }

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LIGHT);
        event.registerRenderBuffer(RIBBONS);
    }

    private static RenderType type(String name, VertexFormat.Mode mode) {
        return RenderType.create(AstralAddon.key(name).toString(), DefaultVertexFormat.POSITION_COLOR,
                mode, 8192, false, false, RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                        .disableTexture().disableDepthMask().disableCull()
                        .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());
    }

    public void finish() {
        buffers.endBatch(LIGHT);
        buffers.endBatch(RIBBONS);
    }

    public void render(ItemEntity item, Style style, Deque<TrailPoint> trail, boolean airborne,
                       @Nullable Vec3 impact, int impactTick, float opacity) {
        var stack = item.getItem();
        var ground = itemRenderer.getModel(stack, item.level(), null, item.getId()).getTransforms()
                .getTransform(ItemDisplayContext.GROUND);
        boolean bobbing = IClientItemExtensions.of(stack).shouldBobAsEntity(stack);
        Vec3 center = new Vec3(item.xOld, item.yOld, item.zOld).lerp(item.position(), partialTick)
                .add(itemOffset(item, ground, bobbing, partialTick)).subtract(cameraPos);
        float age = item.tickCount - 1 + partialTick;
        float phase = age * style.speed + (item.getId() & 31) * 0.71F;
        float sinceImpact = age - impactTick;

        float yaw = phase * 0.31F;
        Vec3 axis = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        Vec3 across = new Vec3(-axis.z, 0, axis.x);
        double radius = style.radius * (1.0 + 0.065 * Mth.sin(phase * 0.77F));
        drawOrbit(center, axis, across.scale(Mth.cos(style.tilt)).add(0, Mth.sin(style.tilt), 0),
                radius, phase, 2.25F, style.primary, opacity);
        drawOrbit(center.add(0, 0.06, 0), across,
                axis.scale(Mth.cos(style.tilt + 0.67F)).add(0, -Mth.sin(style.tilt + 0.67F), 0),
                radius * 0.77, -phase * 1.27F + 1.55F, -1.65F, style.secondary, opacity * 0.82F);

        if (!trail.isEmpty()) {
            boolean inFlight = airborne || (impact != null && sinceImpact < 0F);
            drawTrail(item, ground, bobbing, style, trail, inFlight, age, center, opacity);
        }
        if (impact != null && sinceImpact >= 0F && sinceImpact < IMPACT_TICKS) {
            drawImpact(style, impact.subtract(cameraPos), sinceImpact / IMPACT_TICKS, yaw, opacity);
        }
    }

    private static Vec3 itemOffset(ItemEntity item, ItemTransform ground, boolean bobbing, float tickOffset) {
        float bob = bobbing ? 0.1F + Mth.sin((item.getAge() + tickOffset) / 10F + item.bobOffs) * 0.1F : 0F;
        Vec3 offset = new Vec3(ground.translation.x(), ground.translation.y(), ground.translation.z())
                .yRot(item.getSpin(tickOffset));
        return offset.add(0, bob + 0.25F * ground.scale.y(), 0);
    }

    private void drawOrbit(Vec3 origin, Vec3 axis, Vec3 across, double radius, float angle,
                           float signedSpan, int color, float opacity) {
        float start = angle - signedSpan;
        Vec3 previous = orbitPoint(origin, axis, across, radius, start);
        Vec3 previousSide = orbitSide(previous, axis, across, start);
        float previousFade = 0F;
        for (int step = 1; step <= ARC_STEPS; step++) {
            float t = (float) step / ARC_STEPS;
            float theta = angle - signedSpan * (1F - t);
            Vec3 point = orbitPoint(origin, axis, across, radius, theta);
            Vec3 side = orbitSide(point, axis, across, theta);
            if (side.dot(previousSide) < 0.0) side = side.scale(-1);
            float fade = t * t * opacity * 0.82F;
            StarRainTrail.strip(ribbons, previous, point, previousSide.scale(0.013 * (step - 1) / ARC_STEPS),
                    side.scale(0.013 * t), color, previousFade, fade);
            previous = point;
            previousSide = side;
            previousFade = fade;
        }
        ConstellationRenderer.star(lights, previous, right, up, 0.056, color, opacity * 0.77F);
        Vec3 mote = orbitPoint(origin, axis, across, radius * 1.13, angle - Math.copySign(0.78F, signedSpan));
        ConstellationRenderer.star(lights, mote, right, up, 0.023, color, opacity * 0.51F);
    }

    private Vec3 orbitSide(Vec3 point, Vec3 axis, Vec3 across, float angle) {
        return ribbonSide(point, axis.scale(-Mth.sin(angle)).add(across.scale(0.79 * Mth.cos(angle))));
    }

    private static Vec3 orbitPoint(Vec3 origin, Vec3 axis, Vec3 across, double radius, float angle) {
        return origin.add(axis.scale(radius * Mth.cos(angle))).add(across.scale(radius * 0.79 * Mth.sin(angle)));
    }

    private void drawTrail(ItemEntity item, ItemTransform ground, boolean bobbing, Style style, Deque<TrailPoint> trail,
                           boolean airborne, float age, Vec3 center, float opacity) {
        float fade = airborne ? 1F : Mth.clamp(1F - (age - trail.getLast().tick) / TRAIL_TICKS, 0F, 1F);
        if (fade <= 0F) return;
        var path = new ArrayList<Vec3>(trail.size() + 1);
        if (airborne) path.add(center);
        var points = trail.descendingIterator();
        while (points.hasNext()) {
            TrailPoint sample = points.next();
            if (sample.tick > age) continue;
            // Samples use the same bob and ground transform as the model at that sample's tick.
            Vec3 point = sample.pos.add(itemOffset(item, ground, bobbing, sample.tick - item.tickCount + 1))
                    .subtract(cameraPos);
            if (path.isEmpty() || path.getLast().distanceToSqr(point) > MIN_TRAIL_STEP_SQUARED) path.add(point);
        }
        if (path.size() < 2) return;

        var curve = TrailCurve.smooth(path);
        double length = 0.0;
        for (int i = 1; i < curve.size(); i++) {
            length += curve.get(i - 1).distanceTo(curve.get(i));
        }
        length = Math.min(length, MAX_TRAIL_LENGTH);
        if (length < 0.05) return;

        Vec3 previous = curve.getFirst();
        Vec3 previousSide = ribbonSide(previous, curve.get(1).subtract(previous));
        float previousLife = 1F;
        double travelled = 0.0;
        for (int i = 1; i < curve.size() && travelled < length; i++) {
            Vec3 point = curve.get(i);
            double step = previous.distanceTo(point);
            if (step < 1.0E-5) continue;
            Vec3 next = curve.get(Math.min(i + 1, curve.size() - 1));
            Vec3 side = ribbonSide(point, next.subtract(previous));
            if (side.dot(previousSide) < 0.0) side = side.scale(-1);
            if (travelled + step > length) {
                point = previous.lerp(point, (length - travelled) / step);
            }
            travelled += step;
            float life = (float) Mth.clamp(1.0 - travelled / length, 0.0, 1.0);
            float alpha = opacity * fade * fade;
            StarRainTrail.strip(ribbons, previous, point, previousSide.scale(0.027 * previousLife),
                    side.scale(0.027 * life), style.primary, alpha * previousLife * previousLife * 0.53F,
                    alpha * life * life * 0.53F);
            StarRainTrail.strip(ribbons, previous, point, previousSide.scale(0.009 * previousLife),
                    side.scale(0.009 * life), style.secondary, alpha * previousLife * 0.62F, alpha * life * 0.62F);
            previous = point;
            previousSide = side;
            previousLife = life;
        }
    }

    private void drawImpact(Style style, Vec3 ground, float progress, float angle, float opacity) {
        double radius = 0.19 + 0.61 * (1 - (1 - progress) * (1 - progress));
        float fade = opacity * (1F - progress) * (1F - progress);
        Vec3 surface = ground.add(0, 0.026, 0);
        for (int arc = 0; arc < 3; arc++) {
            float start = angle + arc * Mth.TWO_PI / 3F;
            Vec3 radial = new Vec3(Mth.cos(start), 0, Mth.sin(start));
            float previousAlpha = 0F;
            for (int step = 1; step <= RIPPLE_STEPS; step++) {
                float t = (float) step / RIPPLE_STEPS;
                float theta = start + 1.48F * t;
                Vec3 next = new Vec3(Mth.cos(theta), 0, Mth.sin(theta));
                float alpha = fade * Math.max(0F, Mth.sin(Mth.PI * t));
                StarRainTrail.strip(ribbons, surface.add(radial.scale(radius)), surface.add(next.scale(radius)),
                        radial.scale(0.025), next.scale(0.025), style.secondary, previousAlpha, alpha);
                radial = next;
                previousAlpha = alpha;
            }
            Vec3 spark = surface.add(radial.scale(radius * 0.87)).add(0, 0.09 + 0.27 * progress, 0);
            ConstellationRenderer.star(lights, spark, right, up, 0.05, style.primary, fade);
        }
    }

    private Vec3 ribbonSide(Vec3 point, Vec3 tangent) {
        Vec3 side = tangent.cross(point).normalize();
        return side.lengthSqr() == 0 ? right : side;
    }

    public record TrailPoint(Vec3 pos, int tick) {}

    public enum Style {
        SHELL(0x9DEBFF, 0x7C91FF, 0.37, 0.31F, 0.080F),
        RAIN(0x7ADFFF, 0xA589FF, 0.43, 0.78F, 0.094F),
        PRISM(0xC5ACFF, 0xFFB88C, 0.32, 0.62F, 0.123F),
        GOSSAMER(0xDEC6FF, 0x77BAFF, 0.40, 0.25F, 0.075F),
        CROWN(0xFFBF69, 0xBC82FF, 0.34, 0.58F, 0.106F),
        BOTTLE(0xFFE898, 0xFF9B64, 0.34, 0.38F, 0.100F),
        ARROW(0xC5E5FF, 0x6C9DFF, 0.26, 0.91F, 0.135F),
        STARHAVEN(0x9CE8FF, 0xF2D98D, 0.35, 0.44F, 0.088F),
        ANKH(0x6BF2BE, 0x7CE6FF, 0.35, 0.42F, 0.092F),
        LIBRA(0xF2D27A, 0xDCEEFF, 0.36, 0.36F, 0.088F),
        GUIDING_STAR(0xF7E39A, 0x8FE3FF, 0.36, 0.34F, 0.092F);

        private static final java.util.Map<Item, Style> REGISTRY = new java.util.IdentityHashMap<>();
        private static boolean defaultsRegistered;

        private final int primary;
        private final int secondary;
        private final double radius;
        private final float tilt;
        private final float speed;

        Style(int primary, int secondary, double radius, float tilt, float speed) {
            this.primary = primary;
            this.secondary = secondary;
            this.radius = radius;
            this.tilt = tilt;
            this.speed = speed;
        }

        public static void register(Item item, Style style) {
            if (item != null && style != null) {
                REGISTRY.put(item, style);
            }
        }

        private static void ensureDefaults() {
            if (defaultsRegistered) return;
            defaultsRegistered = true;
            REGISTRY.putIfAbsent(ItemsAA.ASTRAL_SHELL.get(), SHELL);
            REGISTRY.putIfAbsent(ItemsAA.RAINY_SEASON.get(), RAIN);
            REGISTRY.putIfAbsent(ItemsAA.RADIANCE_PRISM.get(), PRISM);
            REGISTRY.putIfAbsent(ItemsAA.CELESTIAL_MANTLE.get(), GOSSAMER);
            REGISTRY.putIfAbsent(ItemsAA.NIGHT_HUNTER_CROWN.get(), CROWN);
            REGISTRY.putIfAbsent(ItemsAA.BOTTLED_STARS.get(), BOTTLE);
            REGISTRY.putIfAbsent(ItemsAA.STARLIGHT_ARROW.get(), ARROW);
            REGISTRY.putIfAbsent(ItemsAA.WHERE_STARS_RETURN.get(), STARHAVEN);
            REGISTRY.putIfAbsent(ItemsAA.STARBLESSED_ANKH.get(), ANKH);
            REGISTRY.putIfAbsent(ItemsAA.LIBRA.get(), LIBRA);
            REGISTRY.putIfAbsent(ItemsAA.GUIDING_STAR.get(), GUIDING_STAR);
        }

        @Nullable
        public static Style forItem(Item item) {
            ensureDefaults();
            return REGISTRY.get(item);
        }
    }
}
