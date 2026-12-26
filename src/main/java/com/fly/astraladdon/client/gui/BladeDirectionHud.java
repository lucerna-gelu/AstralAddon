package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.entity.StarlightArrowRenderer;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;

public final class BladeDirectionHud {
    private static final float ORBIT_RADIUS = 50.0F;
    private static final float ARROW_HEIGHT = 18.0F;
    private static final float ARROW_WIDTH = 9.0F;
    private static final float SWORD_U_MAX = 31.0F / 32.0F;
    private static final int DEFAULT_RGB = 0xE6F0FF;
    private static final int LUCERNA_RGB = 0xFFE79A;

    private static final RenderType SWORD_POINTER = RenderType.create(
            AstralAddon.key("blade_compass_pointer").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(StarlightArrowRenderer.SWORD_STAR)
                    .disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    private static WeakReference<AstralBladeEntity> trackedBlade = new WeakReference<>(null);
    private static float smoothedVisibility;
    private static long lastFrameNanos;

    private BladeDirectionHud() {}

    public static void clear() {
        trackedBlade = new WeakReference<>(null);
        smoothedVisibility = 0F;
        lastFrameNanos = 0L;
    }

    public static void trackLocalBlade(AstralBladeEntity blade) {
        trackedBlade = new WeakReference<>(blade);
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui
                || !client.options.getCameraType().isFirstPerson()
                || client.player.isSpectator() || client.screen != null) {
            smoothedVisibility = 0F;
            lastFrameNanos = 0L;
            return;
        }
        AstralBladeEntity blade = trackedBlade.get();
        if (blade == null || blade.isRemoved() || blade.level() != client.level
                || blade.isEcho() || blade.visualOwner() != client.player.getId()) {
            trackedBlade = new WeakReference<>(null);
            smoothedVisibility = 0F;
            lastFrameNanos = 0L;
            return;
        }

        float partial = delta.getGameTimeDeltaPartialTick(true);
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();
        Vec3 bladePos = blade.getPosition(partial);
        Vec3 rel = bladePos.subtract(camPos);
        if (rel.lengthSqr() < 1.0E-4) {
            return;
        }

        Vector3f lookF = camera.getLookVector();
        Vector3f upF = camera.getUpVector();
        Vec3 forward = new Vec3(lookF.x(), lookF.y(), lookF.z()).normalize();
        Vec3 up = new Vec3(upF.x(), upF.y(), upF.z()).normalize();
        Vec3 right = forward.cross(up);
        if (right.lengthSqr() < 1.0E-6) {
            return;
        }
        right = right.normalize();

        double camZ = rel.dot(forward);
        double camX = rel.dot(right);
        double camY = rel.dot(up);

        double fovDeg = client.options.fov().get() * client.player.getFieldOfViewModifier();
        double tanHalfY = Math.tan(Math.toRadians(Mth.clamp(fovDeg, 30.0, 150.0) * 0.5));
        double aspect = (double) gui.guiWidth() / Math.max(1, gui.guiHeight());
        double tanHalfX = tanHalfY * aspect;

        float targetVisibility;
        if (camZ <= 0.05) {
            targetVisibility = 1.0F;
        } else {
            double ndcX = camX / (camZ * tanHalfX);
            double ndcY = camY / (camZ * tanHalfY);
            double edge = Math.max(Math.abs(ndcX), Math.abs(ndcY));
            targetVisibility = Mth.clamp((float) ((edge - 0.88) / 0.14), 0.0F, 1.0F);
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNanos = nowNanos;
        float blend = 1.0F - (float) Math.exp(-dt * 16.0F);
        smoothedVisibility = Mth.lerp(blend, smoothedVisibility, targetVisibility);
        if (smoothedVisibility <= 0.01F) {
            return;
        }

        // Screen-space direction: +X right, +Y down. Push behind-camera bearings smoothly toward the lower arc
        // so targets behind the player never falsely point upward at 12 o'clock.
        double sx = camX;
        double sy = camZ < 0.0 ? -camY - camZ * 0.65 : -camY;
        double sLen = Math.hypot(sx, sy);
        float angle = sLen > 1.0E-4 ? (float) Math.atan2(sy, sx) : Mth.HALF_PI;

        boolean lucerna = blade.hasVisualAttunement(BladeAttunement.LUCERNA);
        int rgb = lucerna ? LUCERNA_RGB : DEFAULT_RGB;
        boolean striking = blade.isStriking();
        float time = blade.tickCount + partial;
        float pulse = striking ? 0.90F + 0.10F * Mth.sin(time * 0.45F) : 0.84F;
        float alpha = smoothedVisibility * pulse;

        float cx = gui.guiWidth() * 0.5F;
        float cy = gui.guiHeight() * 0.5F;
        float radius = Math.min(ORBIT_RADIUS, Math.min(gui.guiWidth(), gui.guiHeight()) * 0.24F);

        gui.flush();
        PoseStack poses = gui.pose();
        poses.pushPose();
        poses.translate(cx, cy, 0.0F);
        drawSwordPointer(gui, poses, radius, angle, rgb, alpha, striking);
        poses.popPose();
        gui.flush();
    }

    private static void drawSwordPointer(GuiGraphics gui, PoseStack poses, float radius, float angle,
                                         int rgb, float alpha, boolean striking) {
        float dirX = Mth.cos(angle);
        float dirY = Mth.sin(angle);
        float scale = striking ? 1.08F : 0.96F;
        float h = ARROW_HEIGHT * scale;
        float w = ARROW_WIDTH * scale;

        poses.pushPose();
        poses.translate(dirX * radius, dirY * radius, 0.0F);
        // The sword-star texture points toward -Y (up); adding +HALF_PI aligns -Y with (cos(angle), sin(angle)).
        poses.mulPose(Axis.ZP.rotation(angle + Mth.HALF_PI));

        Matrix4f matrix = poses.last().pose();
        VertexConsumer verts = gui.bufferSource().getBuffer(SWORD_POINTER);

        // Soft tinted bloom halo
        drawSwordQuad(verts, matrix, w * 1.28F, h * 1.14F, argb(0.44F * alpha, rgb));
        // Crisp tinted 4-point sword-star body
        drawSwordQuad(verts, matrix, w, h, argb(0.92F * alpha, rgb));
        // Bright white inner star-blade spine
        drawSwordQuad(verts, matrix, w * 0.80F, h * 0.94F, argb(0.94F * alpha, 0xFFFFFF));

        poses.popPose();
    }

    private static void drawSwordQuad(VertexConsumer verts, Matrix4f matrix, float width, float height, int argb) {
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        verts.addVertex(matrix, -hw, hh, 0F).setUv(0F, 1F).setColor(argb);
        verts.addVertex(matrix, hw, hh, 0F).setUv(SWORD_U_MAX, 1F).setColor(argb);
        verts.addVertex(matrix, hw, -hh, 0F).setUv(SWORD_U_MAX, 0F).setColor(argb);
        verts.addVertex(matrix, -hw, -hh, 0F).setUv(0F, 0F).setColor(argb);
    }

    private static int argb(float alpha, int rgb) {
        return Math.round(Mth.clamp(alpha, 0F, 1F) * 255) << 24 | (rgb & 0xFFFFFF);
    }
}
