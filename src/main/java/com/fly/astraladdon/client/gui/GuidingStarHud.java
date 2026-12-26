package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.DivineWhisperText;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * Sacred celestial whisper HUD overlay for the Guiding Star ceremony and Dimmed Star trials:
 * 1. During {@code RETURNING}, a fullscreen shader-driven Starry Cosmos Veil ({@code astraladdon:starry_eclipse})
 *    encroaches organically from every screen edge inward, holds in velvet starry blackness while teleporting
 *    back to the surface, and recedes gracefully from the center outward.
 * 2. Divine-white shader-driven starlight typography renders cleanly ON TOP of the veil for ritual whispers
 *    AND standalone right-click trial whispers from 「黯淡之星」.
 */
public final class GuidingStarHud {
    private static final float WHISPER_FADE_IN = 24F;
    private static final float WHISPER_HOLD = 90F;
    private static final float WHISPER_FADE_OUT = 28F;
    private static final float WHISPER_TOTAL = WHISPER_FADE_IN + WHISPER_HOLD + WHISPER_FADE_OUT;

    private static final float LOCAL_HOLD = 105F;
    private static final float LOCAL_TOTAL = WHISPER_FADE_IN + LOCAL_HOLD + WHISPER_FADE_OUT;

    private static ShaderInstance starryEclipseShader;
    private static String localTitleKey = "";
    private static String localHintKey = "";
    private static long localWhisperTick = -10000L;

    private GuidingStarHud() {}

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("starry_eclipse"),
                DefaultVertexFormat.POSITION_TEX), loaded -> starryEclipseShader = loaded);
    }

    public static void showLocalWhisper(String titleKey, String hintKey) {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        localTitleKey = titleKey == null ? "" : titleKey;
        localHintKey = hintKey == null ? "" : hintKey;
        localWhisperTick = client.level.getGameTime();
    }

    public static void clear() {
        localTitleKey = "";
        localHintKey = "";
        localWhisperTick = -10000L;
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        long now = client.level.getGameTime();
        float time = (now % 24000L) + partial;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        GuidingStarRitual.ClientSession session = GuidingStarRitual.clientSessionFor(client.player.getId());
        if (session != null) {
            // 1. Fullscreen Starry Cosmos Encroachment Veil (drawn FIRST so divine script shines ON TOP!)
            float eclipseCover = 0F;
            if (session.phase == GuidingStarRitual.Phase.RETURNING) {
                float retAge = now - session.clientPhaseTick + partial;
                if (retAge < GuidingStarRitual.RETURN_ECLIPSE_IN_TICKS) {
                    float u = Mth.clamp(retAge / (float) GuidingStarRitual.RETURN_ECLIPSE_IN_TICKS, 0F, 1F);
                    eclipseCover = u * u * (3F - 2F * u);
                    renderStarryEncroachment(graphics, width, height, eclipseCover, time);
                } else if (retAge <= GuidingStarRitual.RETURN_ECLIPSE_HOLD_END) {
                    eclipseCover = 1F;
                    renderStarryEncroachment(graphics, width, height, 1F, time);
                } else if (retAge < GuidingStarRitual.RETURN_ECLIPSE_OUT_END) {
                    float u = Mth.clamp((retAge - GuidingStarRitual.RETURN_ECLIPSE_HOLD_END)
                            / (float) (GuidingStarRitual.RETURN_ECLIPSE_OUT_END - GuidingStarRitual.RETURN_ECLIPSE_HOLD_END), 0F, 1F);
                    eclipseCover = 1F - u * u * (3F - 2F * u);
                    renderStarryEncroachment(graphics, width, height, eclipseCover, time);
                }
            }

            // 2. Sacred Divine Whisper Overlay for active ceremony
            if (!session.whisperKey.isEmpty()) {
                float age = now - session.whisperChangedTick + partial;
                boolean persistWishPrompt = session.phase == GuidingStarRitual.Phase.IN_COURTYARD
                        && "guiding_star.astraladdon.whisper.speak_wish".equals(session.whisperKey);
                boolean isGrantedWish = session.phase == GuidingStarRitual.Phase.FULFILLING
                        || session.phase == GuidingStarRitual.Phase.COMPLETED
                        || session.phase == GuidingStarRitual.Phase.RETURNING;

                float alpha;
                if (age < 0F) {
                    alpha = 0F;
                } else if (age < WHISPER_FADE_IN) {
                    float u = age / WHISPER_FADE_IN;
                    alpha = u * u * (3F - 2F * u);
                } else if (isGrantedWish) {
                    if (session.phase == GuidingStarRitual.Phase.RETURNING) {
                        float retAge = now - session.clientPhaseTick + partial;
                        if (retAge < GuidingStarRitual.RETURN_ECLIPSE_OUT_END) {
                            alpha = 1.0F;
                        } else {
                            float u = Mth.clamp((retAge - GuidingStarRitual.RETURN_ECLIPSE_OUT_END)
                                    / (float) (GuidingStarRitual.RETURN_TOTAL_TICKS - GuidingStarRitual.RETURN_ECLIPSE_OUT_END), 0F, 1F);
                            alpha = (1F - u) * (1F - u);
                        }
                    } else {
                        alpha = 0.94F + 0.06F * Mth.sin((age - WHISPER_FADE_IN) * 0.055F);
                    }
                } else if (persistWishPrompt) {
                    alpha = 0.90F + 0.10F * Mth.sin((age - WHISPER_FADE_IN) * 0.055F);
                } else if (age < WHISPER_FADE_IN + WHISPER_HOLD) {
                    alpha = 1.0F;
                } else if (age < WHISPER_TOTAL) {
                    float u = (age - WHISPER_FADE_IN - WHISPER_HOLD) / WHISPER_FADE_OUT;
                    alpha = (1F - u) * (1F - u);
                } else {
                    alpha = 0F;
                }

                if (alpha > 0.02F) {
                    String hintKey = persistWishPrompt ? "guiding_star.astraladdon.whisper.offer_hint" : "";
                    renderDivineWhisper(graphics, client.font, width, height, session.whisperKey, hintKey,
                            alpha, age, 36F, eclipseCover);
                    return;
                }
            }
        }

        // 3. Standalone Dimmed Star trial divine whisper (right-click)
        if (!localTitleKey.isEmpty()) {
            float age = now - localWhisperTick + partial;
            if (age >= LOCAL_TOTAL || age < -20F) {
                localTitleKey = "";
                localHintKey = "";
                return;
            }
            float alpha;
            if (age < 0F) {
                alpha = 0F;
            } else if (age < WHISPER_FADE_IN) {
                float u = age / WHISPER_FADE_IN;
                alpha = u * u * (3F - 2F * u);
            } else if (age < WHISPER_FADE_IN + LOCAL_HOLD) {
                alpha = 1.0F;
            } else {
                float u = (age - WHISPER_FADE_IN - LOCAL_HOLD) / WHISPER_FADE_OUT;
                alpha = (1F - u) * (1F - u);
            }
            if (alpha > 0.02F) {
                renderDivineWhisper(graphics, client.font, width, height, localTitleKey, localHintKey,
                        alpha, age, 16F, 0F);
            }
        }
    }

    /**
     * Draws a single clean fullscreen quad via {@code astraladdon:starry_eclipse} with depth testing
     * and culling disabled and an explicit full-viewport quad (0..width, 0..height), making it completely
     * immune to GUI layer depth conflicts, upstream PoseStack transforms, or grid banding.
     */
    private static void renderStarryEncroachment(GuiGraphics graphics, int width, int height,
                                                 float cover, float time) {
        if (cover <= 0.005F || width <= 0 || height <= 0) return;
        graphics.flush();

        ShaderInstance shader = starryEclipseShader;
        if (shader == null) {
            int argb = FastColor.ARGB32.color(Math.round(Mth.clamp(cover, 0F, 1F) * 255F), 1, 1, 4);
            graphics.fill(RenderType.guiOverlay(), 0, 0, width, height, argb);
            graphics.flush();
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        try {
            shader.safeGetUniform("Cover").set(Mth.clamp(cover, 0F, 1F));
            shader.safeGetUniform("Time").set(time * 0.05F);
            shader.safeGetUniform("Aspect").set(width / (float) Math.max(1, height));
            RenderSystem.setShader(() -> shader);

            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.addVertex(0F, 0F, 0F).setUv(0F, 0F);
            bb.addVertex(0F, (float) height, 0F).setUv(0F, 1F);
            bb.addVertex((float) width, (float) height, 0F).setUv(1F, 1F);
            bb.addVertex((float) width, 0F, 0F).setUv(1F, 0F);
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
        }
    }

    private static void renderDivineWhisper(GuiGraphics graphics, Font font, int width, int height,
                                            String titleKey, String hintKey, float alpha,
                                            float age, float hintDelay, float eclipseCover) {
        Component text = Component.translatable(titleKey);
        int textW = Math.max(1, font.width(text));
        float baseScale = Mth.lerp(eclipseCover, 2.10F, 2.45F);
        float maxTextSpan = width * 0.72F;
        float scale = Math.min(baseScale, Math.max(1.15F, maxTextSpan / textW));

        float riseIn = (1F - Mth.clamp(age / WHISPER_FADE_IN, 0F, 1F)) * 7.5F;
        float gentleFloat = Mth.sin(age * 0.055F) * 1.2F;
        int centerX = width / 2;
        float baseFracY = Mth.lerp(eclipseCover, 0.21F, 0.44F);
        float bannerY = height * baseFracY + riseIn + gentleFloat;

        // Flanking sacred white starlight filigree hairlines + four-point star ornaments
        float expand = Mth.clamp(age / (WHISPER_FADE_IN * 1.15F), 0F, 1F);
        float smoothExp = 1F - (1F - expand) * (1F - expand);
        int innerGap = Math.round(textW * scale * 0.5F) + 18;
        int outerSpan = Math.min(width / 2 - 12, innerGap + Math.round(smoothExp * (46F + eclipseCover * 26F)));
        int midY = Math.round(bannerY + font.lineHeight * scale * 0.5F) - 1;

        int rayOuter = FastColor.ARGB32.color(Math.round(alpha * 55F), 255, 255, 255);
        int rayInner = FastColor.ARGB32.color(Math.round(alpha * 220F), 250, 253, 255);
        int starBright = FastColor.ARGB32.color(Math.round(alpha * 255F), 255, 255, 255);
        int starHalo = FastColor.ARGB32.color(Math.round(alpha * 125F), 220, 238, 255);

        if (outerSpan > innerGap + 4) {
            int midPoint = (innerGap + outerSpan) / 2;
            graphics.fill(RenderType.guiOverlay(), centerX - outerSpan, midY, centerX - midPoint, midY + 1, rayOuter);
            graphics.fill(RenderType.guiOverlay(), centerX - midPoint, midY, centerX - innerGap, midY + 1, rayInner);
            graphics.fill(RenderType.guiOverlay(), centerX + innerGap, midY, centerX + midPoint, midY + 1, rayInner);
            graphics.fill(RenderType.guiOverlay(), centerX + midPoint, midY, centerX + outerSpan, midY + 1, rayOuter);

            drawTinyFourPointStar(graphics, centerX - innerGap - 3, midY, starBright, starHalo);
            drawTinyFourPointStar(graphics, centerX + innerGap + 3, midY, starBright, starHalo);
        }

        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            var poses = graphics.pose();
            poses.pushPose();
            poses.translate(centerX, bannerY, 0F);
            poses.scale(scale, scale, 1F);
            float x = -textW * 0.5F;

            int outerGlow = FastColor.ARGB32.color(Math.round(alpha * (36F + eclipseCover * 22F)), 232, 244, 255);
            int innerGlow = FastColor.ARGB32.color(Math.round(alpha * (72F + eclipseCover * 26F)), 255, 255, 255);
            if (alpha > 0.08F) {
                graphics.drawString(font, text, Math.round(x - 1.5F), -1, outerGlow, false);
                graphics.drawString(font, text, Math.round(x + 1.5F), -1, outerGlow, false);
                graphics.drawString(font, text, Math.round(x - 1.5F), 1, outerGlow, false);
                graphics.drawString(font, text, Math.round(x + 1.5F), 1, outerGlow, false);
                graphics.drawString(font, text, Math.round(x) - 1, 0, innerGlow, false);
                graphics.drawString(font, text, Math.round(x) + 1, 0, innerGlow, false);
                graphics.drawString(font, text, Math.round(x), -1, innerGlow, false);
                graphics.drawString(font, text, Math.round(x), 1, innerGlow, false);
            }
            graphics.flush();

            if (!DivineWhisperText.render(text, font, x, 0F, alpha, poses.last().pose(), graphics.bufferSource())) {
                int fallback = FastColor.ARGB32.color(Math.round(alpha * 255F), 252, 254, 255);
                graphics.drawString(font, text, Math.round(x), 0, fallback, true);
            }
            poses.popPose();

            if (!hintKey.isEmpty() && age > hintDelay) {
                float hintAlpha = Mth.clamp((age - hintDelay) / 20F, 0F, 1F) * alpha * 0.86F;
                if (hintAlpha > 0.02F) {
                    Component hint = Component.translatable(hintKey);
                    int hintCol = FastColor.ARGB32.color(Math.round(hintAlpha * 255F), 218, 228, 242);
                    graphics.drawCenteredString(font, hint, centerX, Math.round(bannerY + font.lineHeight * scale + 10F), hintCol);
                }
            }
            graphics.flush();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static void drawTinyFourPointStar(GuiGraphics graphics, int cx, int cy, int core, int halo) {
        graphics.fill(RenderType.guiOverlay(), cx - 2, cy, cx + 3, cy + 1, halo);
        graphics.fill(RenderType.guiOverlay(), cx, cy - 2, cx + 1, cy + 3, halo);
        graphics.fill(RenderType.guiOverlay(), cx - 1, cy, cx + 2, cy + 1, core);
        graphics.fill(RenderType.guiOverlay(), cx, cy - 1, cx + 1, cy + 2, core);
    }
}
