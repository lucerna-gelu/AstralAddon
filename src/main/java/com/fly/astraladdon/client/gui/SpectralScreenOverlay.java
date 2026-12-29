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

/**
 * Pure screen-edge atmospheric refraction feedback for「星界虚影」(Astral Phantasm) in first-person
 * (zero HUD icons, bars, or text):
 * <ul>
 *   <li>Subtle icy-cyan/violet astral seam vignette along the outer screen edges while micro-phasing through walls.</li>
 *   <li>Brief directional edge shimmer on 5-stage phase immunity, projectile pass-through, and adaptation closures.</li>
 * </ul>
 */
public final class SpectralScreenOverlay {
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
    // Directional edge weights for directional immunity / projectile pulses (left, right, top, bottom).
    private static float weightLeft = 1.0F, weightRight = 1.0F, weightTop = 1.0F, weightBottom = 1.0F;
    private static long lastFrameNanos;

    private SpectralScreenOverlay() {}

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
        if (forward.lengthSqr() < 1.0E-4) forward = new Vec3(0.0, 0.0, 1.0);
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        // Source sits opposite to incoming velocity vector.
        Vec3 fromDir = incomingWorldDir.normalize().scale(-1.0);
        float sideDot = (float) Mth.clamp(fromDir.dot(right), -1.0, 1.0);
        float frontDot = (float) Mth.clamp(fromDir.dot(forward), -1.0, 1.0);
        float wLeft = 0.45F + Math.max(0.0F, -sideDot) * 0.75F;
        float wRight = 0.45F + Math.max(0.0F, sideDot) * 0.75F;
        float wTop = 0.40F + Math.max(0.0F, frontDot) * 0.65F;
        float wBottom = 0.40F + Math.max(0.0F, -frontDot) * 0.65F;
        triggerPulse(rgb, strength, duration, wLeft, wRight, wTop, wBottom);
    }

    private static float currentPulseStrength() {
        if (pulseElapsed >= pulseDuration || pulseAlpha <= 0.005F) return 0.0F;
        float t = pulseElapsed / pulseDuration;
        float env = (1.0F - t) * (1.0F - t);
        return pulseAlpha * env;
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || !SpectralAuthority.has(player)) {
            phaseBlend = 0.0F;
            lastFrameNanos = 0L;
            return;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNanos = nowNanos;

        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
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

        float w = gui.guiWidth();
        float h = gui.guiHeight();
        gui.flush();
        Matrix4f mat = gui.pose().last().pose();
        VertexConsumer vc = gui.bufferSource().getBuffer(EDGE_GLOW);

        if (phaseBlend > 0.008F) {
            float time = (player.tickCount + delta.getGameTimeDeltaPartialTick(true)) * 0.14F;
            float shimmer = 0.88F + 0.12F * Mth.sin(time);
            float baseA = phaseBlend * 0.24F * shimmer;
            float sideThick = w * 0.115F;
            float vertThick = h * 0.125F;
            // Subtle icy-cyan/violet veil exclusively along the screen edges (center stays 100% clear).
            drawEdgeFrame(vc, mat, w, h, sideThick, vertThick, CYAN, VIOLET, baseA, 1.0F, 1.0F, 0.85F, 0.85F);
        }

        if (activePulse > 0.005F) {
            float sideThick = w * 0.135F;
            float vertThick = h * 0.140F;
            drawEdgeFrame(vc, mat, w, h, sideThick, vertThick, pulseRgb, VIOLET,
                    activePulse, weightLeft, weightRight, weightTop, weightBottom);
        }

        gui.bufferSource().endBatch(EDGE_GLOW);
        gui.flush();
    }

    private static void drawEdgeFrame(VertexConsumer vc, Matrix4f mat, float w, float h,
                                      float sideThick, float vertThick, int primaryRgb, int cornerRgb,
                                      float alpha, float wL, float wR, float wT, float wB) {
        int cL = argb(primaryRgb, alpha * wL);
        int cR = argb(primaryRgb, alpha * wR);
        int cT = argb(cornerRgb, alpha * wT * 0.85F);
        int cB = argb(cornerRgb, alpha * wB * 0.85F);
        int zero = argb(primaryRgb, 0.0F);

        // Left band
        quad(vc, mat, 0, 0, sideThick, 0, sideThick, h, 0, h, cL, zero, zero, cL);
        // Right band
        quad(vc, mat, w - sideThick, 0, w, 0, w, h, w - sideThick, h, zero, cR, cR, zero);
        // Top band
        quad(vc, mat, 0, 0, w, 0, w, vertThick, 0, vertThick, cT, cT, zero, zero);
        // Bottom band
        quad(vc, mat, 0, h - vertThick, w, h - vertThick, w, h, 0, h, zero, zero, cB, cB);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat,
                             float x0, float y0, float x1, float y1,
                             float x2, float y2, float x3, float y3,
                             int c0, int c1, int c2, int c3) {
        vc.addVertex(mat, x0, y0, 0.0F).setColor(c0);
        vc.addVertex(mat, x1, y1, 0.0F).setColor(c1);
        vc.addVertex(mat, x2, y2, 0.0F).setColor(c2);
        vc.addVertex(mat, x3, y3, 0.0F).setColor(c3);
    }

    private static int argb(int rgb, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255.0F), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }
}
