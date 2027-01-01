package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.fly.astraladdon.common.spectral.SpectralMovement;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class SpectralScreenOverlay {

    private static final int CYAN = 0x58A6FF;
    private static final int VIOLET = 0x9260FF;

    private static final RenderType EDGE_GLOW = RenderType.create(
            AstralAddon.key("spectral_screen_edge").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    private static float phaseBlend;
    private static float pulseAlpha;
    private static float pulseDuration = 0.35F;
    private static float pulseElapsed = 1.0F;
    private static int pulseRgb = CYAN;
    private static float weightLeft = 1.0F;
    private static float weightRight = 1.0F;
    private static float weightTop = 1.0F;
    private static float weightBottom = 1.0F;
    private static long lastFrameNanos;

    public static void clear() {
        phaseBlend = 0.0F;
        pulseAlpha = 0.0F;
        pulseElapsed = 1.0F;
        lastFrameNanos = 0L;
    }

    public static void triggerPulse(int rgb, float strength, float durationSeconds,
                                    float left, float right, float top, float bottom) {
        if (strength < currentPulseStrength() * 0.75F) return;
        pulseRgb = rgb;
        pulseAlpha = Mth.clamp(strength, 0.0F, 0.45F);
        pulseDuration = Math.max(0.15F, durationSeconds);
        pulseElapsed = 0.0F;
        weightLeft = left;
        weightRight = right;
        weightTop = top;
        weightBottom = bottom;
    }

    public static void triggerDirectionalPulse(Player local, Vec3 incomingWorldDir, int rgb, float strength, float duration) {
        if (incomingWorldDir.lengthSqr() < 1.0E-4) {
            triggerPulse(rgb, strength, duration, 1.0F, 1.0F, 0.75F, 0.75F);
            return;
        }
        Vec3 forward = local.getLookAngle().multiply(1.0, 0.0, 1.0);
        if (forward.lengthSqr() < 1.0E-4) {
            forward = new Vec3(0.0, 0.0, 1.0);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        // The impact source lies opposite to the incoming velocity direction.
        Vec3 fromDir = incomingWorldDir.normalize().scale(-1.0);
        float sideDot = (float) Mth.clamp(fromDir.dot(right), -1.0, 1.0);
        float frontDot = (float) Mth.clamp(fromDir.dot(forward), -1.0, 1.0);
        float leftWeight = 0.45F + Math.max(0.0F, -sideDot) * 0.75F;
        float rightWeight = 0.45F + Math.max(0.0F, sideDot) * 0.75F;
        float topWeight = 0.40F + Math.max(0.0F, frontDot) * 0.65F;
        float bottomWeight = 0.40F + Math.max(0.0F, -frontDot) * 0.65F;
        triggerPulse(rgb, strength, duration, leftWeight, rightWeight, topWeight, bottomWeight);
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || client.level == null || client.options.hideGui || !SpectralAuthority.has(player)) {
            phaseBlend = 0.0F;
            lastFrameNanos = 0L;
            return;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNanos = nowNanos;

        boolean firstPerson = client.options.getCameraType().isFirstPerson();
        float targetPhase = (firstPerson && SpectralMovement.phaseHeight(player) > 0.0) ? 1.0F : 0.0F;
        float rate = targetPhase > phaseBlend ? 16.0F : 9.0F;
        phaseBlend = Mth.lerp(1.0F - (float) Math.exp(-dt * rate), phaseBlend, targetPhase);

        if (pulseElapsed < pulseDuration) {
            pulseElapsed += dt;
        }
        float activePulse = firstPerson ? currentPulseStrength() : 0.0F;

        if (phaseBlend <= 0.008F && activePulse <= 0.005F) {
            return;
        }

        float width = gui.guiWidth();
        float height = gui.guiHeight();
        gui.flush();
        Matrix4f pose = gui.pose().last().pose();
        VertexConsumer vertices = gui.bufferSource().getBuffer(EDGE_GLOW);

        if (phaseBlend > 0.008F) {
            float time = (player.tickCount + delta.getGameTimeDeltaPartialTick(true)) * 0.14F;
            float shimmer = 0.88F + 0.12F * Mth.sin(time);
            float baseAlpha = phaseBlend * 0.24F * shimmer;
            float sideThick = width * 0.115F;
            float vertThick = height * 0.125F;
            drawEdgeFrame(vertices, pose, width, height, sideThick, vertThick, CYAN, VIOLET, baseAlpha,
                    1.0F, 1.0F, 0.85F, 0.85F);
        }

        if (activePulse > 0.005F) {
            float sideThick = width * 0.135F;
            float vertThick = height * 0.140F;
            drawEdgeFrame(vertices, pose, width, height, sideThick, vertThick, pulseRgb, VIOLET,
                    activePulse, weightLeft, weightRight, weightTop, weightBottom);
        }

        gui.bufferSource().endBatch(EDGE_GLOW);
        gui.flush();
    }

    private static float currentPulseStrength() {
        if (pulseElapsed >= pulseDuration || pulseAlpha <= 0.005F) return 0.0F;
        float progress = pulseElapsed / pulseDuration;
        float envelope = (1.0F - progress) * (1.0F - progress);
        return pulseAlpha * envelope;
    }

    private static void drawEdgeFrame(VertexConsumer vertices, Matrix4f pose, float width, float height,
                                      float sideThick, float vertThick, int primaryRgb, int cornerRgb,
                                      float alpha, float leftWeight, float rightWeight, float topWeight, float bottomWeight) {
        int leftColor = argb(primaryRgb, alpha * leftWeight);
        int rightColor = argb(primaryRgb, alpha * rightWeight);
        int topColor = argb(cornerRgb, alpha * topWeight * 0.85F);
        int bottomColor = argb(cornerRgb, alpha * bottomWeight * 0.85F);
        int clear = argb(primaryRgb, 0.0F);

        quad(vertices, pose, 0F, 0F, sideThick, 0F, sideThick, height, 0F, height, leftColor, clear, clear, leftColor);
        quad(vertices, pose, width - sideThick, 0F, width, 0F, width, height, width - sideThick, height, clear, rightColor, rightColor, clear);
        quad(vertices, pose, 0F, 0F, width, 0F, width, vertThick, 0F, vertThick, topColor, topColor, clear, clear);
        quad(vertices, pose, 0F, height - vertThick, width, height - vertThick, width, height, 0F, height, clear, clear, bottomColor, bottomColor);
    }

    private static void quad(VertexConsumer vertices, Matrix4f pose,
                             float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3,
                             int color0, int color1, int color2, int color3) {
        vertices.addVertex(pose, x0, y0, 0.0F).setColor(color0);
        vertices.addVertex(pose, x1, y1, 0.0F).setColor(color1);
        vertices.addVertex(pose, x2, y2, 0.0F).setColor(color2);
        vertices.addVertex(pose, x3, y3, 0.0F).setColor(color3);
    }

    private static int argb(int rgb, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255.0F), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }
}
