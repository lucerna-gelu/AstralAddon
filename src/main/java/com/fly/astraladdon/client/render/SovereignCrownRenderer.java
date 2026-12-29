package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.CoronationEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders the permanent 12-constellation Sovereign Crown above crowned players' heads
 * (matching the Act 4 coronation crown circlet, inner gold ring, 12 constellation stars, and connecting starlight filaments).
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class SovereignCrownRenderer {
    private static final BladeAttunement[] ORDER = BladeAttunement.values();
    private static final int COUNT = ORDER.length;
    private static final double CROWN_RADIUS = 0.44;
    private static final int RING_SEGMENTS = 36;

    /** Depth-tested additive triangle layer so the crown naturally respects world occlusion. */
    private static final RenderType CROWN_STARS = RenderType.create(
            AstralAddon.key("sovereign_crown_stars").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 4096, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private SovereignCrownRenderer() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        float time = (mc.level.getGameTime() % 24000L) + partial;
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();

        List<Vec3> crownCenters = null;
        for (Player player : mc.level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isInvisible()) continue;
            if (!Sovereign.crowned(player)) continue;
            if (firstPerson && player == mc.player) continue;
            if (CoronationEffects.isPlayerInCeremonyCrown(player)) continue;

            Vec3 headWorld = player.getPosition(partial).add(0.0, player.getBbHeight() + 0.36, 0.0);
            if (headWorld.distanceToSqr(camPos) > 96.0 * 96.0) continue;

            if (crownCenters == null) crownCenters = new ArrayList<>(2);
            crownCenters.add(headWorld.subtract(camPos));
        }

        if (crownCenters == null || crownCenters.isEmpty()) return;

        var buffers = mc.renderBuffers().bufferSource();
        double spin = time * 0.022;

        // Pass 1: Dual horizontal starlight circlet rings (flush before opening the second non-fixed RenderType!).
        VertexConsumer ribbons = buffers.getBuffer(StarRainTrail.GEOMETRY);
        for (Vec3 crownCenter : crownCenters) {
            drawHorizontalRing(ribbons, crownCenter, CROWN_RADIUS, 0.015, 0xCBEAFF, 0.68F);
            drawHorizontalRing(ribbons, crownCenter.add(0.0, 0.032, 0.0), CROWN_RADIUS * 0.82, 0.010, 0xF6E09C, 0.56F);
        }
        buffers.endBatch(StarRainTrail.GEOMETRY);

        // Pass 2: Twelve constellation-colored 4-point stars + connecting starlight filaments.
        VertexConsumer stars = buffers.getBuffer(CROWN_STARS);
        for (Vec3 crownCenter : crownCenters) {
            drawCrownStars(stars, crownCenter, camRight, camUp, spin, time);
        }
        buffers.endBatch(CROWN_STARS);
    }

    private static void drawCrownStars(VertexConsumer stars, Vec3 crownCenter,
                                       Vec3 camRight, Vec3 camUp, double spin, float time) {
        Vec3 prevStar = null;
        Vec3 firstStar = null;
        for (int i = 0; i < COUNT; i++) {
            double ang = spin + i * (Math.TAU / COUNT);
            double waveY = 0.022 * Math.sin(ang * 3.0 + time * 0.075);
            Vec3 pt = crownCenter.add(Math.cos(ang) * CROWN_RADIUS, waveY, Math.sin(ang) * CROWN_RADIUS);
            int rgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
            ConstellationRenderer.star(stars, pt, camRight, camUp, 0.044, rgb, 0.94F, 0.78F);
            if (prevStar != null) {
                ConstellationRenderer.connection(stars, prevStar, pt, 0.068, 0xDCEFFF, 1.0F, 0.44F, 0.24F);
            } else {
                firstStar = pt;
            }
            prevStar = pt;
        }
        if (prevStar != null && firstStar != null) {
            ConstellationRenderer.connection(stars, prevStar, firstStar, 0.068, 0xDCEFFF, 1.0F, 0.44F, 0.24F);
        }
    }

    private static void drawHorizontalRing(VertexConsumer ribbons, Vec3 center, double radius,
                                           double halfWidth, int rgb, float alpha) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = (i / (double) RING_SEGMENTS) * Math.TAU;
            double a1 = ((i + 1) / (double) RING_SEGMENTS) * Math.TAU;
            Vec3 n0 = new Vec3(Math.cos(a0), 0.0, Math.sin(a0));
            Vec3 n1 = new Vec3(Math.cos(a1), 0.0, Math.sin(a1));
            StarRainTrail.strip(ribbons, center.add(n0.scale(radius)), center.add(n1.scale(radius)),
                    n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }
}
