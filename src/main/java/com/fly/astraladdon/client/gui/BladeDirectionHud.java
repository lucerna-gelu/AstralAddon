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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;

public final class BladeDirectionHud {
    private static final float ORBIT_RADIUS = 50.0F;
    private static final float OVERLAP_ANGLE_RAD = 0.26F;
    private static final float OVERLAP_RADIAL_SPLIT = 5.5F;
    private static final float ARROW_HEIGHT = 18.0F;
    private static final float ARROW_WIDTH = 9.0F;
    private static final float SWORD_U_MAX = 31.0F / 32.0F;
    private static final int DEFAULT_RGB = 0xE6F0FF;
    private static final int LUCERNA_RGB = 0xFFE79A;
    private static final int SOVEREIGN_WHITE_HALO_RGB = 0xFFF2C8;
    private static final int SOVEREIGN_WHITE_BODY_RGB = 0xF2F7FF;
    private static final int DARK_TWIN_HALO_RGB = 0x7A3CFF;
    private static final int DARK_TWIN_BODY_RGB = 0xB484FF;
    private static final int DARK_TWIN_CORE_RGB = 0x16082B;

    private static final RenderType SWORD_POINTER = RenderType.create(
            AstralAddon.key("blade_compass_pointer").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(StarlightArrowRenderer.SWORD_STAR)
                    .disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).build());

    private static final RenderType SWORD_POINTER_DARK_CORE = RenderType.create(
            AstralAddon.key("blade_compass_pointer_dark_core").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1024, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(StarlightArrowRenderer.SWORD_STAR)
                    .disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ALPHA).build());

    private static final TrackedSlot WHITE_SLOT = new TrackedSlot(false);
    private static final TrackedSlot DARK_SLOT = new TrackedSlot(true);
    private static long lastFrameNanos;

    private BladeDirectionHud() {}

    public static void clear() {
        WHITE_SLOT.reset();
        DARK_SLOT.reset();
        lastFrameNanos = 0L;
    }

    public static void trackLocalBlade(AstralBladeEntity blade) {
        if (blade.isDarkTwin()) {
            DARK_SLOT.blade = new WeakReference<>(blade);
        } else {
            WHITE_SLOT.blade = new WeakReference<>(blade);
        }
    }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui
                || !client.options.getCameraType().isFirstPerson()
                || client.player.isSpectator() || client.screen != null) {
            WHITE_SLOT.smoothedVisibility = 0F;
            DARK_SLOT.smoothedVisibility = 0F;
            lastFrameNanos = 0L;
            return;
        }

        AstralBladeEntity whiteBlade = resolveActiveBlade(WHITE_SLOT, client);
        AstralBladeEntity darkBlade = resolveActiveBlade(DARK_SLOT, client);
        if (whiteBlade == null && darkBlade == null) {
            lastFrameNanos = 0L;
            return;
        }

        float partial = delta.getGameTimeDeltaPartialTick(true);
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 camPos = camera.getPosition();

        Vector3f lookF = camera.getLookVector();
        Vector3f upF = camera.getUpVector();
        Vec3 forward = new Vec3(lookF.x(), lookF.y(), lookF.z()).normalize();
        Vec3 up = new Vec3(upF.x(), upF.y(), upF.z()).normalize();
        Vec3 right = forward.cross(up);
        if (right.lengthSqr() < 1.0E-6) {
            return;
        }
        right = right.normalize();

        double fovDeg = client.options.fov().get() * client.player.getFieldOfViewModifier();
        double tanHalfY = Math.tan(Math.toRadians(Mth.clamp(fovDeg, 30.0, 150.0) * 0.5));
        double aspect = (double) gui.guiWidth() / Math.max(1, gui.guiHeight());
        double tanHalfX = tanHalfY * aspect;

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((nowNanos - lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNanos = nowNanos;
        float blend = 1.0F - (float) Math.exp(-dt * 16.0F);

        PointerData white = computePointer(WHITE_SLOT, whiteBlade, partial, camPos, forward, right, up, tanHalfX, tanHalfY, blend);
        PointerData dark = computePointer(DARK_SLOT, darkBlade, partial, camPos, forward, right, up, tanHalfX, tanHalfY, blend);
        if (white == null && dark == null) {
            return;
        }

        float cx = gui.guiWidth() * 0.5F;
        float cy = gui.guiHeight() * 0.5F;
        float baseRadius = Math.min(ORBIT_RADIUS, Math.min(gui.guiWidth(), gui.guiHeight()) * 0.24F);
        float whiteRadius = baseRadius;
        float darkRadius = baseRadius;

        // If both twin pointers converge toward the same bearing, gently separate them radially so neither hides the other.
        if (white != null && dark != null) {
            float diff = Math.abs(wrapAngleDiff(white.angle - dark.angle));
            if (diff < OVERLAP_ANGLE_RAD) {
                float sep = (1.0F - diff / OVERLAP_ANGLE_RAD) * OVERLAP_RADIAL_SPLIT;
                whiteRadius = baseRadius + sep;
                darkRadius = baseRadius - sep;
            }
        }

        gui.flush();
        PoseStack poses = gui.pose();
        poses.pushPose();
        poses.translate(cx, cy, 0.0F);

        // Pass 1 (additive glow/body): draw Dark Sword halo & body first, then White Sword so White stays crisp on top.
        VertexConsumer additiveVerts = gui.bufferSource().getBuffer(SWORD_POINTER);
        if (dark != null) {
            drawDarkAdditivePointer(additiveVerts, poses, darkRadius, dark);
        }
        if (white != null) {
            drawLightPointer(additiveVerts, poses, whiteRadius, white);
        }
        gui.bufferSource().endBatch(SWORD_POINTER);

        // Pass 2 (alpha blend): stamp the Dark Sword's obsidian-indigo core spine on top of its violet aura.
        if (dark != null) {
            VertexConsumer darkCoreVerts = gui.bufferSource().getBuffer(SWORD_POINTER_DARK_CORE);
            drawDarkCorePointer(darkCoreVerts, poses, darkRadius, dark);
            gui.bufferSource().endBatch(SWORD_POINTER_DARK_CORE);
        }

        poses.popPose();
        gui.flush();
    }

    @Nullable
    private static AstralBladeEntity resolveActiveBlade(TrackedSlot slot, Minecraft client) {
        AstralBladeEntity blade = slot.blade.get();
        if (blade == null || blade.isRemoved() || blade.level() != client.level
                || blade.isEcho() || blade.isDarkTwin() != slot.darkTwin
                || blade.visualOwner() != client.player.getId()) {
            slot.reset();
            return null;
        }
        return blade;
    }

    @Nullable
    private static PointerData computePointer(TrackedSlot slot, @Nullable AstralBladeEntity blade, float partial,
                                              Vec3 camPos, Vec3 forward, Vec3 right, Vec3 up,
                                              double tanHalfX, double tanHalfY, float blend) {
        if (blade == null) {
            slot.smoothedVisibility = 0F;
            return null;
        }

        Vec3 rel = blade.getPosition(partial).subtract(camPos);
        float targetVisibility;
        double camZ = 0.0;
        double camX = 0.0;
        double camY = 0.0;
        if (blade.isVoidHidden() || rel.lengthSqr() < 1.0E-4) {
            targetVisibility = 0.0F;
        } else {
            camZ = rel.dot(forward);
            camX = rel.dot(right);
            camY = rel.dot(up);
            if (camZ <= 0.05) {
                targetVisibility = 1.0F;
            } else {
                double ndcX = camX / (camZ * tanHalfX);
                double ndcY = camY / (camZ * tanHalfY);
                double edge = Math.max(Math.abs(ndcX), Math.abs(ndcY));
                targetVisibility = Mth.clamp((float) ((edge - 0.88) / 0.14), 0.0F, 1.0F);
            }
        }

        slot.smoothedVisibility = Mth.lerp(blend, slot.smoothedVisibility, targetVisibility);
        if (slot.smoothedVisibility <= 0.01F) {
            return null;
        }

        // Screen-space direction: +X right, +Y down. Push behind-camera bearings smoothly toward the lower arc
        // so targets behind the player never falsely point upward at 12 o'clock.
        float angle;
        if (rel.lengthSqr() >= 1.0E-4 && !blade.isVoidHidden()) {
            double sx = camX;
            double sy = camZ < 0.0 ? -camY - camZ * 0.65 : -camY;
            double sLen = Math.hypot(sx, sy);
            angle = sLen > 1.0E-4 ? (float) Math.atan2(sy, sx) : Mth.HALF_PI;
            slot.lastAngle = angle;
        } else {
            angle = slot.lastAngle;
        }

        boolean striking = blade.isStriking();
        float time = blade.tickCount + partial;
        float pulse = striking ? 0.90F + 0.10F * Mth.sin(time * 0.45F) : 0.84F;
        float alpha = slot.smoothedVisibility * pulse;
        boolean sovereign = blade.isSovereign();
        boolean lucerna = blade.hasVisualAttunement(BladeAttunement.LUCERNA);
        return new PointerData(angle, alpha, striking, sovereign, lucerna);
    }

    private static void drawLightPointer(VertexConsumer verts, PoseStack poses, float radius, PointerData data) {
        float dirX = Mth.cos(data.angle);
        float dirY = Mth.sin(data.angle);
        float scale = data.striking ? 1.08F : 0.96F;
        float h = ARROW_HEIGHT * scale;
        float w = ARROW_WIDTH * scale;

        int haloRgb = data.sovereign ? SOVEREIGN_WHITE_HALO_RGB : (data.lucerna ? LUCERNA_RGB : DEFAULT_RGB);
        int bodyRgb = data.sovereign ? SOVEREIGN_WHITE_BODY_RGB : (data.lucerna ? LUCERNA_RGB : DEFAULT_RGB);

        poses.pushPose();
        poses.translate(dirX * radius, dirY * radius, 0.0F);
        // The sword-star texture points toward -Y (up); adding +HALF_PI aligns -Y with (cos(angle), sin(angle)).
        poses.mulPose(Axis.ZP.rotation(data.angle + Mth.HALF_PI));

        Matrix4f matrix = poses.last().pose();
        // Soft tinted bloom halo
        drawSwordQuad(verts, matrix, w * 1.28F, h * 1.14F, argb(0.44F * data.alpha, haloRgb));
        // Crisp tinted 4-point sword-star body
        drawSwordQuad(verts, matrix, w, h, argb(0.92F * data.alpha, bodyRgb));
        // Bright white inner star-blade spine
        drawSwordQuad(verts, matrix, w * 0.80F, h * 0.94F, argb(0.94F * data.alpha, 0xFFFFFF));

        poses.popPose();
    }

    private static void drawDarkAdditivePointer(VertexConsumer verts, PoseStack poses, float radius, PointerData data) {
        float dirX = Mth.cos(data.angle);
        float dirY = Mth.sin(data.angle);
        float scale = data.striking ? 1.08F : 0.96F;
        float h = ARROW_HEIGHT * scale;
        float w = ARROW_WIDTH * scale;

        poses.pushPose();
        poses.translate(dirX * radius, dirY * radius, 0.0F);
        poses.mulPose(Axis.ZP.rotation(data.angle + Mth.HALF_PI));

        Matrix4f matrix = poses.last().pose();
        // Royal-violet outer aura
        drawSwordQuad(verts, matrix, w * 1.34F, h * 1.18F, argb(0.56F * data.alpha, DARK_TWIN_HALO_RGB));
        // Amethyst-lavender rim silhouette
        drawSwordQuad(verts, matrix, w * 1.04F, h * 1.02F, argb(0.92F * data.alpha, DARK_TWIN_BODY_RGB));

        poses.popPose();
    }

    private static void drawDarkCorePointer(VertexConsumer verts, PoseStack poses, float radius, PointerData data) {
        float dirX = Mth.cos(data.angle);
        float dirY = Mth.sin(data.angle);
        float scale = data.striking ? 1.08F : 0.96F;
        float h = ARROW_HEIGHT * scale;
        float w = ARROW_WIDTH * scale;

        poses.pushPose();
        poses.translate(dirX * radius, dirY * radius, 0.0F);
        poses.mulPose(Axis.ZP.rotation(data.angle + Mth.HALF_PI));

        Matrix4f matrix = poses.last().pose();
        // Deep obsidian-indigo dark sword core stamped cleanly inside the glowing amethyst rim
        drawSwordQuad(verts, matrix, w * 0.78F, h * 0.90F, argb(0.92F * data.alpha, DARK_TWIN_CORE_RGB));

        poses.popPose();
    }

    private static float wrapAngleDiff(float rad) {
        float d = (rad + Mth.PI) % Mth.TWO_PI;
        if (d < 0.0F) d += Mth.TWO_PI;
        return d - Mth.PI;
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

    private static final class TrackedSlot {
        private final boolean darkTwin;
        private WeakReference<AstralBladeEntity> blade = new WeakReference<>(null);
        private float smoothedVisibility;
        private float lastAngle = Mth.HALF_PI;

        private TrackedSlot(boolean darkTwin) {
            this.darkTwin = darkTwin;
        }

        private void reset() {
            blade = new WeakReference<>(null);
            smoothedVisibility = 0F;
        }
    }

    private record PointerData(float angle, float alpha, boolean striking, boolean sovereign, boolean lucerna) {}
}
