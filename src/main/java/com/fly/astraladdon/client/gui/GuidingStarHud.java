package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.GuidingStarEffects;
import com.fly.astraladdon.client.render.DivineWhisperText;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * Pixel-font cinematic divine whisper HUD overlay for the Guiding Star ceremony and Dimmed Star trials:
 * 1. During {@code RETURNING}, renders the fullscreen Starry Cosmos Veil ({@code astraladdon:starry_eclipse}).
 * 2. Renders native Minecraft pixel typography with a soft astral backdrop, tapered starlight hairlines,
 *    staggered per-glyph starlight condensation, and diagonal specular sheen via {@code astraladdon:divine_whisper}.
 * 3. Dispatches relic-specific whisper motifs via an extensible {@link MotifRenderer} registry.
 */
public final class GuidingStarHud {
    @FunctionalInterface
    public interface MotifRenderer {
        void render(VertexConsumer vc, Matrix4f pose, float cx, float cy, float lineH,
                    float outerSpan, float alpha, float age, float smoothExp,
                    int primaryRgb, int secondaryRgb, int coreRgb);
    }

    private static final Map<WishEffectPalette.WhisperMotif, MotifRenderer> MOTIF_RENDERERS =
            new EnumMap<>(WishEffectPalette.WhisperMotif.class);

    static {
        registerMotifRenderer(WishEffectPalette.WhisperMotif.EQUINOX_SCALES, GuidingStarHud::drawEquinoxScalesMotif);
        registerMotifRenderer(WishEffectPalette.WhisperMotif.SOVEREIGN, GuidingStarHud::drawSovereignMotif);
        registerMotifRenderer(WishEffectPalette.WhisperMotif.STAR_FLARE, GuidingStarHud::drawStarFlareMotif);
        // Reserved slot for Spectral Artifact ("虚实之交"): replace with its dedicated motif renderer when ready.
        registerMotifRenderer(WishEffectPalette.WhisperMotif.SPECTRAL, GuidingStarHud::drawSpectralMotifPlaceholder);
    }

    public static void registerMotifRenderer(WishEffectPalette.WhisperMotif motif, MotifRenderer renderer) {
        if (motif != null && renderer != null) {
            MOTIF_RENDERERS.put(motif, renderer);
        }
    }
    private static final float WHISPER_FADE_IN = 26F;
    private static final float WHISPER_HOLD = 92F;
    private static final float WHISPER_FADE_OUT = 32F;
    private static final float WHISPER_TOTAL = WHISPER_FADE_IN + WHISPER_HOLD + WHISPER_FADE_OUT;

    private static final float LOCAL_HOLD = 108F;
    private static final float LOCAL_TOTAL = WHISPER_FADE_IN + LOCAL_HOLD + WHISPER_FADE_OUT;

    private static final int NEUTRAL_PRIMARY_RGB = 0xB8D8FF;
    private static final int NEUTRAL_SECONDARY_RGB = 0xDCEFFF;
    private static final int NEUTRAL_CORE_RGB = 0xFFFFFF;

    private static ShaderInstance starryEclipseShader;
    private static String localTitleKey = "";
    private static String localHintKey = "";
    private static int localConstellationOrdinal = -1;
    private static boolean localSovereignStyle = false;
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
        localConstellationOrdinal = -1;
        localSovereignStyle = false;
        localWhisperTick = client.level.getGameTime();
    }

    public static void showSovereignWhisper(String titleKey, int constellationOrdinal) {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        localTitleKey = titleKey == null ? "" : titleKey;
        localHintKey = "";
        localConstellationOrdinal = constellationOrdinal;
        localSovereignStyle = true;
        localWhisperTick = client.level.getGameTime();
    }

    public static void clearLocalWhisperIf(String titleKey) {
        if (titleKey != null && titleKey.equals(localTitleKey)) {
            clear();
        }
    }

    public static void clear() {
        localTitleKey = "";
        localHintKey = "";
        localConstellationOrdinal = -1;
        localSovereignStyle = false;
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
                boolean persistAscentPrompt = session.phase == GuidingStarRitual.Phase.ASCENDING
                        && "guiding_star.astraladdon.whisper.come_forward".equals(session.whisperKey);
                boolean persistWishPrompt = session.phase == GuidingStarRitual.Phase.IN_COURTYARD
                        && "guiding_star.astraladdon.whisper.speak_wish".equals(session.whisperKey);
                boolean persistCrownPrompt = session.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                        && com.fly.astraladdon.common.guidingstar.Coronation.WHISPER_CROWN_HERE.equals(session.whisperKey);
                boolean isGrantedWish = session.phase == GuidingStarRitual.Phase.FULFILLING
                        || session.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                        || session.phase == GuidingStarRitual.Phase.CORONATION_CEREMONY
                        || session.phase == GuidingStarRitual.Phase.COMPLETED
                        || session.phase == GuidingStarRitual.Phase.RETURNING;

                float alpha;
                float fadeOutProgress = 0F;
                if (age < 0F) {
                    alpha = 0F;
                } else if (age < WHISPER_FADE_IN) {
                    float u = age / WHISPER_FADE_IN;
                    alpha = u * u * (3F - 2F * u);
                } else if (com.fly.astraladdon.common.guidingstar.Coronation.WISH.equals(session.whisperKey)) {
                    // Fade out "你渴望群星" cleanly right before "你的王冠在这里" enters at FULFILL_END (82t).
                    fadeOutProgress = Mth.clamp((age - 54F) / 24F, 0F, 1F);
                    alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
                } else if (persistCrownPrompt) {
                    alpha = 0.95F + 0.05F * Mth.sin((age - WHISPER_FADE_IN) * 0.055F);
                } else if (isGrantedWish) {
                    if (session.phase == GuidingStarRitual.Phase.RETURNING) {
                        float retAge = now - session.clientPhaseTick + partial;
                        if (retAge < GuidingStarRitual.RETURN_ECLIPSE_OUT_END) {
                            alpha = 1.0F;
                        } else {
                            fadeOutProgress = Mth.clamp((retAge - GuidingStarRitual.RETURN_ECLIPSE_OUT_END)
                                    / (float) (GuidingStarRitual.RETURN_TOTAL_TICKS - GuidingStarRitual.RETURN_ECLIPSE_OUT_END), 0F, 1F);
                            alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
                        }
                    } else {
                        alpha = 0.96F + 0.04F * Mth.sin((age - WHISPER_FADE_IN) * 0.055F);
                    }
                } else if (persistAscentPrompt || persistWishPrompt) {
                    alpha = 0.94F + 0.06F * Mth.sin((age - WHISPER_FADE_IN) * 0.055F);
                } else if (age < WHISPER_FADE_IN + WHISPER_HOLD) {
                    alpha = 1.0F;
                } else if (age < WHISPER_TOTAL) {
                    fadeOutProgress = (age - WHISPER_FADE_IN - WHISPER_HOLD) / WHISPER_FADE_OUT;
                    alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
                } else {
                    alpha = 0F;
                }

                if (persistWishPrompt) {
                    // Fade the courtyard wish prompt in & out in lockstep with the black cosmos dome.
                    alpha *= GuidingStarEffects.localRealmBlend(partial);
                }

                if (alpha > 0.02F) {
                    String hintKey = persistWishPrompt
                            ? "guiding_star.astraladdon.whisper.offer_hint"
                            : (persistCrownPrompt ? com.fly.astraladdon.common.guidingstar.Coronation.WHISPER_CROWN_HINT : "");
                    WishEffectPalette grantedPalette = isGrantedWish ? session.wishPalette : null;
                    renderDivineWhisper(graphics, client.font, width, height,
                            Component.translatable(session.whisperKey).getString(), hintKey,
                            alpha, fadeOutProgress, age, time, persistCrownPrompt ? 24F : 36F, eclipseCover, grantedPalette);
                    return;
                }
            }
        }

        // 3. Standalone Dimmed Star trial / Sovereign constellation summon divine whisper
        if (!localTitleKey.isEmpty()) {
            float age = now - localWhisperTick + partial;
            if (age >= LOCAL_TOTAL || age < -20F) {
                clear();
                return;
            }
            float alpha;
            float fadeOutProgress = 0F;
            if (age < 0F) {
                alpha = 0F;
            } else if (age < WHISPER_FADE_IN) {
                float u = age / WHISPER_FADE_IN;
                alpha = u * u * (3F - 2F * u);
            } else if (age < WHISPER_FADE_IN + LOCAL_HOLD) {
                alpha = 1.0F;
            } else {
                fadeOutProgress = (age - WHISPER_FADE_IN - LOCAL_HOLD) / WHISPER_FADE_OUT;
                alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
            }
            if (alpha > 0.02F) {
                String resolvedText;
                WishEffectPalette palette = null;
                var allStars = com.fly.astraladdon.common.attunement.BladeAttunement.values();
                if (localConstellationOrdinal >= 0 && localConstellationOrdinal < allStars.length) {
                    var star = allStars[localConstellationOrdinal];
                    resolvedText = Component.translatable(localTitleKey, star.constellation().getName()).getString();
                    int cstRgb = star.constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    palette = WishEffectPalette.of(cstRgb, WishEffectPalette.WhisperMotif.SOVEREIGN);
                } else {
                    resolvedText = Component.translatable(localTitleKey).getString();
                    if (localSovereignStyle) {
                        palette = WishEffectPalette.of(0x3989ED, 0x80DAFF, 0xF5FCFF, WishEffectPalette.WhisperMotif.SOVEREIGN);
                    }
                }
                renderDivineWhisper(graphics, client.font, width, height, resolvedText, localHintKey,
                        alpha, fadeOutProgress, age, time, 16F, 0F, palette);
            }
        }
    }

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
                                            String raw, String hintKey, float alpha, float fadeOutProgress,
                                            float age, float time, float hintDelay, float eclipseCover,
                                            @Nullable WishEffectPalette grantedPalette) {
        boolean relicGranted = grantedPalette != null;
        int primaryRgb = relicGranted ? grantedPalette.primaryRgb() : NEUTRAL_PRIMARY_RGB;
        int secondaryRgb = relicGranted ? grantedPalette.secondaryRgb() : NEUTRAL_SECONDARY_RGB;
        int coreRgb = relicGranted ? grantedPalette.coreRgb() : NEUTRAL_CORE_RGB;
        WishEffectPalette.WhisperMotif motif = relicGranted
                ? grantedPalette.whisperMotif() : WishEffectPalette.WhisperMotif.NONE;

        int[] codePoints = raw.codePoints().toArray();
        int glyphCount = Math.max(1, codePoints.length);

        // Gentle expanding letter spacing (tracking) for monumental cinematic breath
        float trackProgress = Mth.clamp(age / 120F, 0F, 1F);
        float trackEase = 1F - (1F - trackProgress) * (1F - trackProgress);
        float maxSpacing = glyphCount <= 8 ? (relicGranted ? 2.6F : 1.75F) : 0.75F;
        float minSpacing = glyphCount <= 8 ? (relicGranted ? 0.9F : 0.45F) : 0.15F;
        float letterSpacing = Mth.lerp(trackEase, minSpacing, maxSpacing);

        String[] glyphs = new String[codePoints.length];
        int[] glyphWidths = new int[codePoints.length];
        float rawSpan = 0F;
        for (int i = 0; i < codePoints.length; i++) {
            glyphs[i] = new String(Character.toChars(codePoints[i]));
            glyphWidths[i] = font.width(glyphs[i]);
            rawSpan += glyphWidths[i];
            if (i + 1 < codePoints.length) rawSpan += letterSpacing;
        }
        rawSpan = Math.max(1F, rawSpan);

        float baseScale = Mth.lerp(eclipseCover, relicGranted ? 2.25F : 2.05F, 2.50F);
        float maxTextSpan = width * 0.74F;
        float scale = Math.min(baseScale, Math.max(1.12F, maxTextSpan / rawSpan));

        float pixelSpanW = rawSpan * scale;
        float pixelLineH = font.lineHeight * scale;
        int centerX = width / 2;
        float baseFracY = Mth.lerp(eclipseCover, 0.21F, 0.43F);
        float gentleFloat = Mth.sin(age * 0.048F) * 0.9F;
        float dissolveLift = fadeOutProgress * fadeOutProgress * 5.0F;
        float bannerY = height * baseFracY + gentleFloat - dissolveLift;
        float midY = bannerY + pixelLineH * 0.5F - 0.5F;

        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            Matrix4f screenPose = graphics.pose().last().pose();
            VertexConsumer guiVc = graphics.bufferSource().getBuffer(RenderType.gui());

            // Layer 1: Feathered midnight-astral atmospheric backdrop band + delicate themed luminance core
            drawAtmosphericBackdrop(guiVc, screenPose, centerX, midY, pixelSpanW, pixelLineH,
                    alpha, eclipseCover, primaryRgb, relicGranted);

            // Layer 2: Tapered symmetrical starlight hairlines + relic-matched signature motif
            float expand = Mth.clamp(age / (WHISPER_FADE_IN * 1.1F), 0F, 1F);
            float smoothExp = 1F - (1F - expand) * (1F - expand);
            drawFiligreeAndMotif(guiVc, screenPose, width, centerX, midY, pixelSpanW, pixelLineH,
                    alpha, age, smoothExp, eclipseCover, primaryRgb, secondaryRgb, coreRgb, motif);

            // Layer 3: Relic-granted restrained horizontal Anamorphic Star Flare on entry
            if (relicGranted && age >= 0F && age < 32F) {
                drawAnamorphicStarFlare(guiVc, screenPose, width, centerX, midY, age, alpha, primaryRgb, coreRgb);
            }
            graphics.flush();

            // Layer 4: Per-glyph starlight condensation + tasteful breathing spirit ghosting + flowing shader glyphs
            float stagger = Math.min(2.6F, 18.0F / glyphCount);
            float breathe = 0.5F + 0.5F * Mth.sin(time * 0.085F);
            float ghostShiftX = 0.72F + 0.42F * breathe;
            float ghostShiftY = 0.55F + 0.25F * breathe;
            var poses = graphics.pose();
            poses.pushPose();
            poses.translate(centerX, bannerY, 0F);
            poses.scale(scale, scale, 1F);

            float originX = -rawSpan * 0.5F;
            float cursorX = originX;
            float relicBoost = relicGranted ? 1.0F : 0.0F;
            Matrix4f textPose = poses.last().pose();

            // Pass 4a: Subtle breathing ethereal spirit afterimages (重影) behind the core strokes
            for (int i = 0; i < glyphs.length; i++) {
                float gw = glyphWidths[i];
                float revealU = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                float revealEase = revealU * revealU * (3F - 2F * revealU);
                float charOut = Mth.clamp(fadeOutProgress * 1.18F - i * (0.18F / glyphCount), 0F, 1F);
                float gAlpha = alpha * revealEase * (1F - charOut * 0.35F);
                float riseY = (1F - revealEase) * 2.4F - charOut * charOut * (1.8F + (i % 3) * 0.9F);
                if (gAlpha > 0.05F) {
                    int sideGhost = argb(gAlpha * (0.20F + 0.10F * (1F - breathe)), secondaryRgb);
                    int upGhost = argb(gAlpha * (0.14F + 0.08F * breathe), primaryRgb);
                    font.drawInBatch(glyphs[i], cursorX - ghostShiftX, riseY, sideGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                    font.drawInBatch(glyphs[i], cursorX + ghostShiftX, riseY, sideGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                    font.drawInBatch(glyphs[i], cursorX, riseY - ghostShiftY, upGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                }
                cursorX += gw + letterSpacing;
            }
            graphics.flush();

            // Pass 4b: Main shader-driven flowing-light glyphs
            cursorX = originX;
            for (int i = 0; i < glyphs.length; i++) {
                float gw = glyphWidths[i];
                float revealU = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                float revealEase = revealU * revealU * (3F - 2F * revealU);

                // Subtle per-glyph upward stardust lift when dissolving out
                float charOut = Mth.clamp(fadeOutProgress * 1.18F - i * (0.18F / glyphCount), 0F, 1F);
                float gAlpha = alpha * revealEase * (1F - charOut * 0.35F);

                float riseY = (1F - revealEase) * 2.4F - charOut * charOut * (1.8F + (i % 3) * 0.9F);
                if (gAlpha > 0.02F) {
                    if (!DivineWhisperText.renderGlyph(glyphs[i], font, cursorX, riseY,
                            originX, rawSpan, gAlpha, primaryRgb, coreRgb, relicBoost,
                            textPose, graphics.bufferSource())) {
                        int fallback = FastColor.ARGB32.color(Math.round(gAlpha * 255F),
                                (coreRgb >> 16) & 0xFF, (coreRgb >> 8) & 0xFF, coreRgb & 0xFF);
                        graphics.drawString(font, glyphs[i], Math.round(cursorX), Math.round(riseY), fallback, true);
                    }
                }
                cursorX += gw + letterSpacing;
            }
            graphics.flush();

            // Crisp vertical starlight condensation glints drawn in a single clean batch over materializing glyphs
            cursorX = originX;
            VertexConsumer glintVc = null;
            for (int i = 0; i < glyphs.length; i++) {
                float gw = glyphWidths[i];
                float revealU = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                if (revealU > 0.04F && revealU < 0.88F) {
                    float flash = Mth.sin(revealU * Mth.PI);
                    float flashAlpha = flash * flash * alpha * (relicGranted ? 0.92F : 0.72F);
                    if (flashAlpha > 0.03F) {
                        if (glintVc == null) {
                            glintVc = graphics.bufferSource().getBuffer(RenderType.gui());
                        }
                        float gx = cursorX + gw * 0.5F;
                        float gy = font.lineHeight * 0.48F;
                        float halfH = 4.2F + 2.6F * flash;
                        int coreCol = argb(flashAlpha, coreRgb);
                        int haloCol = argb(flashAlpha * 0.55F, primaryRgb);
                        int clearCol = argb(0F, primaryRgb);
                        quadGrad(glintVc, textPose, gx - 0.35F, gy - halfH, gx + 0.35F, gy, clearCol, haloCol, haloCol, clearCol);
                        quadGrad(glintVc, textPose, gx - 0.35F, gy, gx + 0.35F, gy + halfH, haloCol, clearCol, clearCol, haloCol);
                        solidQuad(glintVc, textPose, gx - 1.4F * flash, gy - 0.25F, gx + 1.4F * flash, gy + 0.25F, coreCol);
                        solidQuad(glintVc, textPose, gx - 0.35F, gy - 0.45F, gx + 0.35F, gy + 0.45F, coreCol);
                    }
                }
                cursorX += gw + letterSpacing;
            }
            graphics.flush();
            poses.popPose();

            // Layer 6: Rising crisp pixel stardust motes (+ extra dissolve sparkles on exit)
            VertexConsumer moteVc = graphics.bufferSource().getBuffer(RenderType.gui());
            drawStardustMotes(moteVc, graphics.pose().last().pose(), centerX, midY, pixelSpanW, pixelLineH,
                    alpha, fadeOutProgress, time, primaryRgb, secondaryRgb, coreRgb, relicGranted);
            graphics.flush();

            // Layer 7: Subtle secondary hint line below
            if (!hintKey.isEmpty() && age > hintDelay) {
                float hintIn = Mth.clamp((age - hintDelay) / 22F, 0F, 1F);
                float hintAlpha = hintIn * hintIn * (3F - 2F * hintIn) * alpha * 0.88F;
                if (hintAlpha > 0.02F) {
                    Component hint = Component.translatable(hintKey);
                    int hintY = Math.round(bannerY + pixelLineH + 12F);
                    int hintCol = FastColor.ARGB32.color(Math.round(hintAlpha * 255F), 214, 226, 244);
                    graphics.drawCenteredString(font, hint, centerX, hintY, hintCol);
                    int hintW = font.width(hint);
                    int dotCol = argb(hintAlpha * 0.65F, primaryRgb);
                    graphics.fill(RenderType.guiOverlay(), centerX - hintW / 2 - 7, hintY + 3, centerX - hintW / 2 - 5, hintY + 5, dotCol);
                    graphics.fill(RenderType.guiOverlay(), centerX + hintW / 2 + 5, hintY + 3, centerX + hintW / 2 + 7, hintY + 5, dotCol);
                }
            }
            graphics.flush();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static void drawAtmosphericBackdrop(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                                float spanW, float lineH, float alpha, float eclipseCover,
                                                int primaryRgb, boolean relicGranted) {
        float halfW = spanW * 0.56F + 58F;
        float halfH = lineH * 0.95F + (relicGranted ? 20F : 15F);

        // Soft midnight-cosmos ink veil so bright white marble never washes out divine script
        float darkStrength = alpha * (1F - eclipseCover * 0.72F) * (relicGranted ? 0.54F : 0.44F);
        if (darkStrength > 0.01F) {
            int centerInk = FastColor.ARGB32.color(Math.round(darkStrength * 255F), 4, 8, 20);
            int edgeInk = FastColor.ARGB32.color(0, 4, 8, 20);
            drawFeatheredDiamondBand(vc, pose, cx, cy, halfW, halfH, centerInk, edgeInk);
        }

        // Delicate luminous central starlight mist tinted with the whisper palette
        float glowStrength = alpha * (relicGranted ? 0.16F : 0.09F);
        int centerGlow = argb(glowStrength, primaryRgb);
        int edgeGlow = argb(0F, primaryRgb);
        drawFeatheredDiamondBand(vc, pose, cx, cy, spanW * 0.52F + 24F, lineH * 0.68F + 6F, centerGlow, edgeGlow);
    }

    private static void drawFiligreeAndMotif(VertexConsumer vc, Matrix4f pose, int screenW,
                                             float cx, float cy, float spanW, float lineH,
                                             float alpha, float age, float smoothExp, float eclipseCover,
                                             int primaryRgb, int secondaryRgb, int coreRgb,
                                             WishEffectPalette.WhisperMotif motif) {
        float innerGap = spanW * 0.5F + 16F;
        float extraWing = (motif != WishEffectPalette.WhisperMotif.NONE ? 56F : 42F) + eclipseCover * 24F;
        float outerSpan = Math.min(screenW * 0.5F - 14F, innerGap + smoothExp * extraWing);

        int clearCol = argb(0F, primaryRgb);
        int midCol = argb(alpha * 0.72F, primaryRgb);
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);

        // Tapered symmetrical horizontal starlight hairlines
        if (outerSpan > innerGap + 4F) {
            float midX = (innerGap + outerSpan) * 0.52F;
            // Left hairline
            quadGrad(vc, pose, cx - outerSpan, cy - 0.5F, cx - midX, cy + 0.5F, clearCol, clearCol, midCol, midCol);
            quadGrad(vc, pose, cx - midX, cy - 0.5F, cx - innerGap, cy + 0.5F, midCol, midCol, brightCol, brightCol);
            // Right hairline
            quadGrad(vc, pose, cx + innerGap, cy - 0.5F, cx + midX, cy + 0.5F, brightCol, brightCol, midCol, midCol);
            quadGrad(vc, pose, cx + midX, cy - 0.5F, cx + outerSpan, cy + 0.5F, midCol, midCol, clearCol, clearCol);

            drawPixelStar(vc, pose, cx - innerGap - 3F, cy, 2.6F, brightCol, haloCol);
            drawPixelStar(vc, pose, cx + innerGap + 3F, cy, 2.6F, brightCol, haloCol);
        }

        // Dispatch relic-specific signature motif via registry
        MotifRenderer renderer = MOTIF_RENDERERS.get(motif);
        if (renderer != null) {
            renderer.render(vc, pose, cx, cy, lineH, outerSpan, alpha, age, smoothExp,
                    primaryRgb, secondaryRgb, coreRgb);
        }
    }

    private static void drawSovereignMotif(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                           float lineH, float outerSpan, float alpha, float age,
                                           float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        for (int i = 0; i < 12; i++) {
            double angle = Math.TAU * i / 12 + age * 0.009;
            drawPixelStar(vc, pose, cx + (float) Math.cos(angle) * 17 * smoothExp,
                    cy - lineH * 0.85F - 6 + (float) Math.sin(angle) * 4,
                    (i % 3 == 0 ? 2.2F : 1.2F) * smoothExp, brightCol, haloCol);
        }
        drawPixelStar(vc, pose, cx, cy - lineH * 0.85F - 6, 4 * smoothExp, brightCol, haloCol);
    }

    private static void drawStarFlareMotif(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                           float lineH, float outerSpan, float alpha, float age,
                                           float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        float crestY = cy - lineH * 0.72F - 5F;
        drawPixelStar(vc, pose, cx, crestY, 3.6F * smoothExp, brightCol, haloCol);
    }

    /** Reserved placeholder for Spectral Artifact ("虚实之交"); delegates to star-flare crest until bespoke motif is added. */
    private static void drawSpectralMotifPlaceholder(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                                     float lineH, float outerSpan, float alpha, float age,
                                                     float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        drawStarFlareMotif(vc, pose, cx, cy, lineH, outerSpan, alpha, age, smoothExp, primaryRgb, secondaryRgb, coreRgb);
    }

    /**
     * Axiomatic Artifact -> Libra ("你渴望公正") signature motif:
     * - Central golden-ivory fulcrum crest & axis spire above the inscription;
     * - Twin suspended diamond scale-pans at the left & right wing tips that start slightly tilted
     *   and glide with damped equilibrium into perfect horizontal balance.
     */
    private static void drawEquinoxScalesMotif(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                               float lineH, float outerSpan, float alpha, float age,
                                               float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        float crestY = cy - lineH * 0.72F - 7F;
        int goldCol = argb(alpha * 0.90F, primaryRgb);
        int coreCol = argb(alpha * 0.98F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        int clearCol = argb(0F, primaryRgb);

        // Central fulcrum spire & diamond above the whisper
        float barHalf = 22F * smoothExp;
        quadGrad(vc, pose, cx - barHalf, crestY - 0.5F, cx, crestY + 0.5F, clearCol, clearCol, goldCol, goldCol);
        quadGrad(vc, pose, cx, crestY - 0.5F, cx + barHalf, crestY + 0.5F, goldCol, goldCol, clearCol, clearCol);
        solidQuad(vc, pose, cx - 0.5F, crestY - 5F * smoothExp, cx + 0.5F, crestY + 3.5F * smoothExp, coreCol);
        drawPixelStar(vc, pose, cx, crestY, 3.8F * smoothExp, coreCol, haloCol);

        // Damped tilt settling into exact horizontal equilibrium (0.0 tilt by ~age 26)
        float damp = (float) Math.exp(-age * 0.13);
        float tilt = Mth.cos(age * 0.28F) * 3.8F * damp;

        float panOffsetX = Math.max(outerSpan - 6F, 24F);
        drawScalePan(vc, pose, cx - panOffsetX, cy + tilt, alpha * smoothExp, goldCol, coreCol);
        drawScalePan(vc, pose, cx + panOffsetX, cy - tilt, alpha * smoothExp, goldCol, coreCol);
    }

    private static void drawScalePan(VertexConsumer vc, Matrix4f pose, float px, float py,
                                     float alpha, int goldCol, int coreCol) {
        if (alpha <= 0.05F) return;
        // Tiny suspended vertical stem + balanced pixel scale dish + central gem
        solidQuad(vc, pose, px - 0.5F, py - 3.5F, px + 0.5F, py + 2.5F, goldCol);
        solidQuad(vc, pose, px - 4.0F, py + 2.5F, px + 4.0F, py + 3.5F, coreCol);
        solidQuad(vc, pose, px - 2.5F, py + 3.5F, px + 2.5F, py + 4.5F, goldCol);
        solidQuad(vc, pose, px - 1.0F, py - 1.0F, px + 1.0F, py + 1.0F, coreCol);
    }

    /**
     * Restrained horizontal Anamorphic Star Flare on entry for Relic-Granted wishes:
     * snaps crisply outward from center, holds briefly as a razor-sharp starlight beam, and fades cleanly.
     */
    private static void drawAnamorphicStarFlare(VertexConsumer vc, Matrix4f pose, int screenW,
                                                float cx, float cy, float age, float alpha,
                                                int primaryRgb, int coreRgb) {
        float in = Mth.clamp(age / 5.0F, 0F, 1F);
        float out = 1F - Mth.clamp((age - 5.0F) / 25.0F, 0F, 1F);
        float intensity = in * out * out * alpha;
        if (intensity <= 0.015F) return;

        float flareHalfW = screenW * (0.14F + 0.30F * (1F - (1F - in) * (1F - in)));
        float auraHalfH = 5.5F * intensity + 1.5F;

        int coreBright = argb(intensity * 0.95F, coreRgb);
        int coreClear = argb(0F, coreRgb);
        int auraCenter = argb(intensity * 0.42F, primaryRgb);
        int auraClear = argb(0F, primaryRgb);

        // Soft vertical-feathered chromatic aura ribbon
        drawFeatheredDiamondBand(vc, pose, cx, cy, flareHalfW, auraHalfH, auraCenter, auraClear);

        // Razor-sharp 1px horizontal starlight lance
        quadGrad(vc, pose, cx - flareHalfW, cy - 0.6F, cx, cy + 0.6F, coreClear, coreClear, coreBright, coreBright);
        quadGrad(vc, pose, cx, cy - 0.6F, cx + flareHalfW, cy + 0.6F, coreBright, coreBright, coreClear, coreClear);

        // Crisp central diamond burst
        drawPixelStar(vc, pose, cx, cy, 7.5F * intensity + 2.0F, coreBright, auraCenter);
    }

    private static void drawStardustMotes(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                          float spanW, float lineH, float alpha, float fadeOutProgress,
                                          float time, int primaryRgb, int secondaryRgb, int coreRgb,
                                          boolean relicGranted) {
        int count = relicGranted ? 16 : 11;
        if (fadeOutProgress > 0.05F) count += 6;
        float halfSpan = spanW * 0.54F + 14F;

        for (int i = 0; i < count; i++) {
            float seed = (i * 0.61803399F) % 1.0F;
            float period = 52F + (i % 5) * 14F;
            float u = ((time / period) + seed) % 1.0F;
            float fade = u < 0.22F ? (u / 0.22F) : (u > 0.68F ? (1F - (u - 0.68F) / 0.32F) : 1F);
            fade = fade * fade * (3F - 2F * fade);

            float moteAlpha = alpha * fade * (relicGranted ? 0.85F : 0.68F);
            if (fadeOutProgress > 0.05F && i >= (relicGranted ? 16 : 11)) {
                moteAlpha = (1F - fadeOutProgress) * (0.4F + 0.6F * fadeOutProgress) * 1.15F;
            }
            if (moteAlpha <= 0.03F) continue;

            float xNorm = ((i * 0.3719F + 0.13F) % 1.0F) * 2F - 1F;
            float mx = cx + xNorm * halfSpan + Mth.sin(u * Mth.TWO_PI + seed * 9F) * 2.5F;
            float my = cy + lineH * 0.55F - u * (lineH * 1.35F + 14F);
            int rgb = (i % 3 == 0) ? coreRgb : (i % 3 == 1 ? primaryRgb : secondaryRgb);

            if (i % 4 == 0) {
                drawPixelStar(vc, pose, mx, my, 2.2F, argb(moteAlpha, rgb), argb(moteAlpha * 0.45F, primaryRgb));
            } else {
                float sz = (i % 2 == 0) ? 0.9F : 0.6F;
                solidQuad(vc, pose, mx - sz, my - sz, mx + sz, my + sz, argb(moteAlpha, rgb));
            }
        }
    }

    private static void drawFeatheredDiamondBand(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                                 float halfW, float halfH, int centerCol, int edgeCol) {
        quadGrad(vc, pose, cx - halfW, cy - halfH, cx, cy, edgeCol, edgeCol, centerCol, edgeCol);
        quadGrad(vc, pose, cx, cy - halfH, cx + halfW, cy, edgeCol, centerCol, edgeCol, edgeCol);
        quadGrad(vc, pose, cx - halfW, cy, cx, cy + halfH, edgeCol, edgeCol, edgeCol, centerCol);
        quadGrad(vc, pose, cx, cy, cx + halfW, cy + halfH, centerCol, edgeCol, edgeCol, edgeCol);
    }

    private static void drawPixelStar(VertexConsumer vc, Matrix4f pose, float cx, float cy,
                                      float arm, int coreCol, int haloCol) {
        if (arm <= 0.5F) return;
        solidQuad(vc, pose, cx - arm, cy - 0.5F, cx + arm, cy + 0.5F, haloCol);
        solidQuad(vc, pose, cx - 0.5F, cy - arm, cx + 0.5F, cy + arm, haloCol);
        float inner = Math.max(0.8F, arm * 0.45F);
        solidQuad(vc, pose, cx - inner, cy - 0.5F, cx + inner, cy + 0.5F, coreCol);
        solidQuad(vc, pose, cx - 0.5F, cy - inner, cx + 0.5F, cy + inner, coreCol);
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        return FastColor.ARGB32.color(a, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    private static void solidQuad(VertexConsumer vc, Matrix4f pose, float x0, float y0, float x1, float y1, int argb) {
        vc.addVertex(pose, x0, y0, 0F).setColor(argb);
        vc.addVertex(pose, x0, y1, 0F).setColor(argb);
        vc.addVertex(pose, x1, y1, 0F).setColor(argb);
        vc.addVertex(pose, x1, y0, 0F).setColor(argb);
    }

    private static void quadGrad(VertexConsumer vc, Matrix4f pose, float x0, float y0, float x1, float y1,
                                 int tl, int bl, int br, int tr) {
        vc.addVertex(pose, x0, y0, 0F).setColor(tl);
        vc.addVertex(pose, x0, y1, 0F).setColor(bl);
        vc.addVertex(pose, x1, y1, 0F).setColor(br);
        vc.addVertex(pose, x1, y0, 0F).setColor(tr);
    }
}
