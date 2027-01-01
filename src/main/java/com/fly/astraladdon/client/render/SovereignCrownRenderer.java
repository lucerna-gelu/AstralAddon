package com.fly.astraladdon.client.render;

import com.fly.astraladdon.client.effect.CoronationEffects;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

public class SovereignCrownRenderer {

    private static final BladeAttunement[] ORDER = BladeAttunement.values();
    private static final int COUNT = ORDER.length;
    private static final double CROWN_RADIUS = 0.44D;
    private static final int RING_SEGMENTS = 40;

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel level, float partial, long gameTime) {
        Minecraft client = Minecraft.getInstance();
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        float time = (gameTime % 24000L) + partial;
        boolean firstPerson = client.options.getCameraType().isFirstPerson();

        List<Vec3> crownCenters = null;
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.isInvisible()) continue;
            if (!Sovereign.crowned(player)) continue;
            if (firstPerson && player == client.player) continue;
            if (CoronationEffects.isPlayerInCeremonyCrown(player)) continue;

            Vec3 headWorld = player.getPosition(partial).add(0.0D, player.getBbHeight() + 0.36D, 0.0D);
            if (headWorld.distanceToSqr(camPos) > 96.0D * 96.0D) continue;

            if (crownCenters == null) {
                crownCenters = new ArrayList<>(2);
            }
            crownCenters.add(headWorld.subtract(camPos));
        }

        if (crownCenters == null || crownCenters.isEmpty()) return;

        double spin = time * 0.022D;

        VertexConsumer stars = buffers.getBuffer(RenderTypesAA.TRIANGLES_DEPTH);
        for (Vec3 crownCenter : crownCenters) {
            ConstellationRenderer.horizontalRing(stars, crownCenter, CROWN_RADIUS,
                    0.0085D, 2.4D, 0xCBEAFF, 0.72F, RING_SEGMENTS);
            ConstellationRenderer.horizontalRing(stars, crownCenter.add(0.0D, 0.032D, 0.0D), CROWN_RADIUS * 0.82D,
                    0.0062D, 2.1D, 0xF6E09C, 0.58F, RING_SEGMENTS);
            drawCrownStars(stars, crownCenter, camRight, camUp, spin, time);
        }
        buffers.endBatch(RenderTypesAA.TRIANGLES_DEPTH);
    }

    private static void drawCrownStars(VertexConsumer stars, Vec3 crownCenter,
                                       Vec3 camRight, Vec3 camUp, double spin, float time) {
        Vec3 prevStar = null;
        Vec3 firstStar = null;
        for (int i = 0; i < COUNT; i++) {
            double angle = spin + i * (Math.TAU / COUNT);
            double waveY = 0.022D * Math.sin(angle * 3.0D + time * 0.075D);
            Vec3 point = crownCenter.add(Math.cos(angle) * CROWN_RADIUS, waveY, Math.sin(angle) * CROWN_RADIUS);
            int rgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
            ConstellationRenderer.star(stars, point, camRight, camUp, 0.044D, rgb, 0.94F, 0.78F);
            if (prevStar != null) {
                ConstellationRenderer.connection(stars, prevStar, point, 0.068D, 0xDCEFFF, 1.0F, 0.44F, 0.24F);
            } else {
                firstStar = point;
            }
            prevStar = point;
        }
        if (prevStar != null && firstStar != null) {
            ConstellationRenderer.connection(stars, prevStar, firstStar, 0.068D, 0xDCEFFF, 1.0F, 0.44F, 0.24F);
        }
    }
}
