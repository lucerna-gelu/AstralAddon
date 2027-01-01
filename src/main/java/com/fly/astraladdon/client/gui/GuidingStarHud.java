package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.CourtyardCeremonyRegistry;
import com.fly.astraladdon.client.effect.GuidingStarEffects;
import com.fly.astraladdon.client.render.DivineWhisperText;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.guidingstar.Coronation;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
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
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

public class GuidingStarHud {

    private static final float WHISPER_FADE_IN = 26F;
    private static final float WHISPER_HOLD = 92F;
    private static final float WHISPER_FADE_OUT = 32F;
    private static final float WHISPER_TOTAL = WHISPER_FADE_IN + WHISPER_HOLD + WHISPER_FADE_OUT;

    private static final float LOCAL_HOLD = 108F;
    private static final float LOCAL_TOTAL = WHISPER_FADE_IN + LOCAL_HOLD + WHISPER_FADE_OUT;

    private static final int NEUTRAL_PRIMARY_RGB = 0xB8D8FF;
    private static final int NEUTRAL_SECONDARY_RGB = 0xDCEFFF;
    private static final int NEUTRAL_CORE_RGB = 0xFFFFFF;

    private static final Map<WishEffectPalette.WhisperMotif, MotifRenderer> MOTIF_RENDERERS =
            new EnumMap<>(WishEffectPalette.WhisperMotif.class);

    private static ShaderInstance starryEclipseShader;
    private static String localTitleKey = "";
    private static String localHintKey = "";
    private static int localConstellationOrdinal = -1;
    private static boolean localSovereignStyle;
    private static long localWhisperTick = -10000L;

    static {
        registerMotifRenderer(WishEffectPalette.WhisperMotif.EQUINOX_SCALES, GuidingStarHud::drawEquinoxScalesMotif);
        registerMotifRenderer(WishEffectPalette.WhisperMotif.SOVEREIGN, GuidingStarHud::drawSovereignMotif);
        registerMotifRenderer(WishEffectPalette.WhisperMotif.STAR_FLARE, GuidingStarHud::drawStarFlareMotif);
        registerMotifRenderer(WishEffectPalette.WhisperMotif.SPECTRAL, GuidingStarHud::drawSpectralMotifPlaceholder);
    }

    public static void registerMotifRenderer(WishEffectPalette.WhisperMotif motif, MotifRenderer renderer) {
        if (motif != null && renderer != null) {
            MOTIF_RENDERERS.put(motif, renderer);
        }
    }

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("starry_eclipse"),
                DefaultVertexFormat.POSITION_TEX), loaded -> starryEclipseShader = loaded);
    }

    public static void showLocalWhisper(String titleKey, String hintKey) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        localTitleKey = titleKey == null ? "" : titleKey;
        localHintKey = hintKey == null ? "" : hintKey;
        localConstellationOrdinal = -1;
        localSovereignStyle = false;
        localWhisperTick = client.level.getGameTime();
    }

    public static void showSovereignWhisper(String titleKey, int constellationOrdinal) {
        Minecraft client = Minecraft.getInstance();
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
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        long now = client.level.getGameTime();
        float time = (now % 24000L) + partial;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();

        GuidingStarRitual.ClientSession session = GuidingStarRitual.clientSessionFor(client.player.getId());
        if (session != null) {
            // Draw the eclipse veil before the whisper text so the script remains legible on top.
            float eclipseCover = 0F;
            if (session.phase == GuidingStarRitual.Phase.RETURNING) {
                float retAge = now - session.clientPhaseTick + partial;
                if (retAge < GuidingStarRitual.RETURN_ECLIPSE_IN_TICKS) {
                    float progress = Mth.clamp(retAge / (float) GuidingStarRitual.RETURN_ECLIPSE_IN_TICKS, 0F, 1F);
                    eclipseCover = progress * progress * (3F - 2F * progress);
                    renderStarryEncroachment(graphics, width, height, eclipseCover, time);
                } else if (retAge <= GuidingStarRitual.RETURN_ECLIPSE_HOLD_END) {
                    eclipseCover = 1F;
                    renderStarryEncroachment(graphics, width, height, 1F, time);
                } else if (retAge < GuidingStarRitual.RETURN_ECLIPSE_OUT_END) {
                    float progress = Mth.clamp((retAge - GuidingStarRitual.RETURN_ECLIPSE_HOLD_END)
                            / (float) (GuidingStarRitual.RETURN_ECLIPSE_OUT_END - GuidingStarRitual.RETURN_ECLIPSE_HOLD_END), 0F, 1F);
                    eclipseCover = 1F - progress * progress * (3F - 2F * progress);
                    renderStarryEncroachment(graphics, width, height, eclipseCover, time);
                }
            }

            if (!session.whisperKey.isEmpty()) {
                float age = now - session.whisperChangedTick + partial;
                boolean persistAscentPrompt = session.phase == GuidingStarRitual.Phase.ASCENDING
                        && "guiding_star.astraladdon.whisper.come_forward".equals(session.whisperKey);
                boolean persistWishPrompt = session.phase == GuidingStarRitual.Phase.IN_COURTYARD
                        && "guiding_star.astraladdon.whisper.speak_wish".equals(session.whisperKey);
                String ceremonyWaitHint = session.phase == GuidingStarRitual.Phase.CEREMONY_WAIT
                        ? CourtyardCeremonyRegistry.waitWhisperHintKey(session)
                        : null;
                boolean persistWaitPrompt = ceremonyWaitHint != null;
                boolean isGrantedWish = session.phase == GuidingStarRitual.Phase.FULFILLING
                        || session.phase == GuidingStarRitual.Phase.CEREMONY_WAIT
                        || session.phase == GuidingStarRitual.Phase.CEREMONY_ACTIVE
                        || session.phase == GuidingStarRitual.Phase.COMPLETED
                        || session.phase == GuidingStarRitual.Phase.RETURNING;

                float customFadeOut = CourtyardCeremonyRegistry.wishWhisperFadeOut(session, age);
                float alpha;
                float fadeOutProgress = 0F;
                if (age < 0F) {
                    alpha = 0F;
                } else if (age < WHISPER_FADE_IN) {
                    float progress = age / WHISPER_FADE_IN;
                    alpha = progress * progress * (3F - 2F * progress);
                } else if (customFadeOut >= 0F) {
                    fadeOutProgress = customFadeOut;
                    alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
                } else if (persistWaitPrompt) {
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
                    // Sync the courtyard wish prompt fade with the black cosmos dome blend.
                    alpha *= GuidingStarEffects.localRealmBlend(partial);
                }

                if (alpha > 0.02F) {
                    String hintKey = "";
                    if (persistWishPrompt) {
                        hintKey = "guiding_star.astraladdon.whisper.offer_hint";
                    } else if (persistWaitPrompt) {
                        hintKey = ceremonyWaitHint;
                    }
                    WishEffectPalette grantedPalette = isGrantedWish ? session.wishPalette : null;
                    renderDivineWhisper(graphics, client.font, width, height,
                            Component.translatable(session.whisperKey).getString(), hintKey,
                            alpha, fadeOutProgress, age, time, persistWaitPrompt ? 24F : 36F, eclipseCover, grantedPalette);
                    return;
                }
            }
        }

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
                float progress = age / WHISPER_FADE_IN;
                alpha = progress * progress * (3F - 2F * progress);
            } else if (age < WHISPER_FADE_IN + LOCAL_HOLD) {
                alpha = 1.0F;
            } else {
                fadeOutProgress = (age - WHISPER_FADE_IN - LOCAL_HOLD) / WHISPER_FADE_OUT;
                alpha = (1F - fadeOutProgress) * (1F - fadeOutProgress);
            }
            if (alpha > 0.02F) {
                String resolvedText;
                WishEffectPalette palette = null;
                BladeAttunement[] allStars = BladeAttunement.values();
                if (localConstellationOrdinal >= 0 && localConstellationOrdinal < allStars.length) {
                    BladeAttunement star = allStars[localConstellationOrdinal];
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

            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            builder.addVertex(0F, 0F, 0F).setUv(0F, 0F);
            builder.addVertex(0F, (float) height, 0F).setUv(0F, 1F);
            builder.addVertex((float) width, (float) height, 0F).setUv(1F, 1F);
            builder.addVertex((float) width, 0F, 0F).setUv(1F, 0F);
            BufferUploader.drawWithShader(builder.buildOrThrow());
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
                ? grantedPalette.whisperMotif()
                : WishEffectPalette.WhisperMotif.NONE;

        int[] codePoints = raw.codePoints().toArray();
        int glyphCount = Math.max(1, codePoints.length);

        float trackProgress = Mth.clamp(age / 120F, 0F, 1F);
        float trackEase = 1F - (1F - trackProgress) * (1F - trackProgress);
        float maxSpacing = 0.75F;
        float minSpacing = 0.15F;
        if (glyphCount <= 8) {
            maxSpacing = relicGranted ? 2.6F : 1.75F;
            minSpacing = relicGranted ? 0.9F : 0.45F;
        }
        float letterSpacing = Mth.lerp(trackEase, minSpacing, maxSpacing);

        String[] glyphs = new String[codePoints.length];
        int[] glyphWidths = new int[codePoints.length];
        float rawSpan = 0F;
        for (int i = 0; i < codePoints.length; i++) {
            glyphs[i] = new String(Character.toChars(codePoints[i]));
            glyphWidths[i] = font.width(glyphs[i]);
            rawSpan += glyphWidths[i];
            if (i + 1 < codePoints.length) {
                rawSpan += letterSpacing;
            }
        }
        rawSpan = Math.max(1F, rawSpan);

        float baseScale = Mth.lerp(eclipseCover, relicGranted ? 2.25F : 2.05F, 2.50F);
        float maxTextSpan = width * 0.74F;
        float scale = Math.min(baseScale, Math.max(1.12F, maxTextSpan / rawSpan));

        float pixelSpanWidth = rawSpan * scale;
        float pixelLineHeight = font.lineHeight * scale;
        int centerX = width / 2;
        float baseFracY = Mth.lerp(eclipseCover, 0.21F, 0.43F);
        float gentleFloat = Mth.sin(age * 0.048F) * 0.9F;
        float dissolveLift = fadeOutProgress * fadeOutProgress * 5.0F;
        float bannerY = height * baseFracY + gentleFloat - dissolveLift;
        float midY = bannerY + pixelLineHeight * 0.5F - 0.5F;

        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            Matrix4f screenPose = graphics.pose().last().pose();
            VertexConsumer guiVertices = graphics.bufferSource().getBuffer(RenderType.gui());

            drawAtmosphericBackdrop(guiVertices, screenPose, centerX, midY, pixelSpanWidth, pixelLineHeight,
                    alpha, eclipseCover, primaryRgb, relicGranted);

            float expand = Mth.clamp(age / (WHISPER_FADE_IN * 1.1F), 0F, 1F);
            float smoothExp = 1F - (1F - expand) * (1F - expand);
            drawFiligreeAndMotif(guiVertices, screenPose, width, centerX, midY, pixelSpanWidth, pixelLineHeight,
                    alpha, age, smoothExp, eclipseCover, primaryRgb, secondaryRgb, coreRgb, motif);

            if (relicGranted && age >= 0F && age < 32F) {
                drawAnamorphicStarFlare(guiVertices, screenPose, width, centerX, midY, age, alpha, primaryRgb, coreRgb);
            }
            graphics.flush();

            float stagger = Math.min(2.6F, 18.0F / glyphCount);
            float breathe = 0.5F + 0.5F * Mth.sin(time * 0.085F);
            float ghostShiftX = 0.72F + 0.42F * breathe;
            float ghostShiftY = 0.55F + 0.25F * breathe;
            PoseStack poses = graphics.pose();
            poses.pushPose();
            poses.translate(centerX, bannerY, 0F);
            poses.scale(scale, scale, 1F);

            float originX = -rawSpan * 0.5F;
            float cursorX = originX;
            float relicBoost = relicGranted ? 1.0F : 0.0F;
            Matrix4f textPose = poses.last().pose();

            for (int i = 0; i < glyphs.length; i++) {
                float glyphWidth = glyphWidths[i];
                float revealProgress = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                float revealEase = revealProgress * revealProgress * (3F - 2F * revealProgress);
                float charOut = Mth.clamp(fadeOutProgress * 1.18F - i * (0.18F / glyphCount), 0F, 1F);
                float glyphAlpha = alpha * revealEase * (1F - charOut * 0.35F);
                float riseY = (1F - revealEase) * 2.4F - charOut * charOut * (1.8F + (i % 3) * 0.9F);
                if (glyphAlpha > 0.05F) {
                    int sideGhost = argb(glyphAlpha * (0.20F + 0.10F * (1F - breathe)), secondaryRgb);
                    int upGhost = argb(glyphAlpha * (0.14F + 0.08F * breathe), primaryRgb);
                    font.drawInBatch(glyphs[i], cursorX - ghostShiftX, riseY, sideGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                    font.drawInBatch(glyphs[i], cursorX + ghostShiftX, riseY, sideGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                    font.drawInBatch(glyphs[i], cursorX, riseY - ghostShiftY, upGhost, false,
                            textPose, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, 0xF000F0);
                }
                cursorX += glyphWidth + letterSpacing;
            }
            graphics.flush();

            cursorX = originX;
            for (int i = 0; i < glyphs.length; i++) {
                float glyphWidth = glyphWidths[i];
                float revealProgress = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                float revealEase = revealProgress * revealProgress * (3F - 2F * revealProgress);
                float charOut = Mth.clamp(fadeOutProgress * 1.18F - i * (0.18F / glyphCount), 0F, 1F);
                float glyphAlpha = alpha * revealEase * (1F - charOut * 0.35F);
                float riseY = (1F - revealEase) * 2.4F - charOut * charOut * (1.8F + (i % 3) * 0.9F);
                if (glyphAlpha > 0.02F) {
                    if (!DivineWhisperText.renderGlyph(glyphs[i], font, cursorX, riseY,
                            originX, rawSpan, glyphAlpha, primaryRgb, coreRgb, relicBoost,
                            textPose, graphics.bufferSource())) {
                        int fallback = FastColor.ARGB32.color(Math.round(glyphAlpha * 255F),
                                (coreRgb >> 16) & 0xFF, (coreRgb >> 8) & 0xFF, coreRgb & 0xFF);
                        graphics.drawString(font, glyphs[i], Math.round(cursorX), Math.round(riseY), fallback, true);
                    }
                }
                cursorX += glyphWidth + letterSpacing;
            }
            graphics.flush();

            cursorX = originX;
            VertexConsumer glintVertices = null;
            for (int i = 0; i < glyphs.length; i++) {
                float glyphWidth = glyphWidths[i];
                float revealProgress = Mth.clamp((age - i * stagger) / 10.5F, 0F, 1F);
                if (revealProgress > 0.04F && revealProgress < 0.88F) {
                    float flash = Mth.sin(revealProgress * Mth.PI);
                    float flashAlpha = flash * flash * alpha * (relicGranted ? 0.92F : 0.72F);
                    if (flashAlpha > 0.03F) {
                        if (glintVertices == null) {
                            glintVertices = graphics.bufferSource().getBuffer(RenderType.gui());
                        }
                        float glintX = cursorX + glyphWidth * 0.5F;
                        float glintY = font.lineHeight * 0.48F;
                        float halfHeight = 4.2F + 2.6F * flash;
                        int coreCol = argb(flashAlpha, coreRgb);
                        int haloCol = argb(flashAlpha * 0.55F, primaryRgb);
                        int clearCol = argb(0F, primaryRgb);
                        quadGrad(glintVertices, textPose, glintX - 0.35F, glintY - halfHeight, glintX + 0.35F, glintY,
                                clearCol, haloCol, haloCol, clearCol);
                        quadGrad(glintVertices, textPose, glintX - 0.35F, glintY, glintX + 0.35F, glintY + halfHeight,
                                haloCol, clearCol, clearCol, haloCol);
                        solidQuad(glintVertices, textPose, glintX - 1.4F * flash, glintY - 0.25F, glintX + 1.4F * flash, glintY + 0.25F, coreCol);
                        solidQuad(glintVertices, textPose, glintX - 0.35F, glintY - 0.45F, glintX + 0.35F, glintY + 0.45F, coreCol);
                    }
                }
                cursorX += glyphWidth + letterSpacing;
            }
            graphics.flush();
            poses.popPose();

            VertexConsumer moteVertices = graphics.bufferSource().getBuffer(RenderType.gui());
            drawStardustMotes(moteVertices, graphics.pose().last().pose(), centerX, midY, pixelSpanWidth, pixelLineHeight,
                    alpha, fadeOutProgress, time, primaryRgb, secondaryRgb, coreRgb, relicGranted);
            graphics.flush();

            if (!hintKey.isEmpty() && age > hintDelay) {
                float hintIn = Mth.clamp((age - hintDelay) / 22F, 0F, 1F);
                float hintAlpha = hintIn * hintIn * (3F - 2F * hintIn) * alpha * 0.88F;
                if (hintAlpha > 0.02F) {
                    Component hint = Component.translatable(hintKey);
                    int hintY = Math.round(bannerY + pixelLineHeight + 12F);
                    int hintCol = FastColor.ARGB32.color(Math.round(hintAlpha * 255F), 214, 226, 244);
                    graphics.drawCenteredString(font, hint, centerX, hintY, hintCol);
                    int hintWidth = font.width(hint);
                    int dotCol = argb(hintAlpha * 0.65F, primaryRgb);
                    graphics.fill(RenderType.guiOverlay(), centerX - hintWidth / 2 - 7, hintY + 3, centerX - hintWidth / 2 - 5, hintY + 5, dotCol);
                    graphics.fill(RenderType.guiOverlay(), centerX + hintWidth / 2 + 5, hintY + 3, centerX + hintWidth / 2 + 7, hintY + 5, dotCol);
                }
            }
            graphics.flush();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static void drawAtmosphericBackdrop(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                                float spanWidth, float lineHeight, float alpha, float eclipseCover,
                                                int primaryRgb, boolean relicGranted) {
        float halfWidth = spanWidth * 0.56F + 58F;
        float halfHeight = lineHeight * 0.95F + (relicGranted ? 20F : 15F);

        // Darken behind the glyphs so bright marble surfaces do not wash out the text.
        float darkStrength = alpha * (1F - eclipseCover * 0.72F) * (relicGranted ? 0.54F : 0.44F);
        if (darkStrength > 0.01F) {
            int centerInk = FastColor.ARGB32.color(Math.round(darkStrength * 255F), 4, 8, 20);
            int edgeInk = FastColor.ARGB32.color(0, 4, 8, 20);
            drawFeatheredDiamondBand(vertices, pose, centerX, centerY, halfWidth, halfHeight, centerInk, edgeInk);
        }

        float glowStrength = alpha * (relicGranted ? 0.16F : 0.09F);
        int centerGlow = argb(glowStrength, primaryRgb);
        int edgeGlow = argb(0F, primaryRgb);
        drawFeatheredDiamondBand(vertices, pose, centerX, centerY, spanWidth * 0.52F + 24F, lineHeight * 0.68F + 6F, centerGlow, edgeGlow);
    }

    private static void drawFiligreeAndMotif(VertexConsumer vertices, Matrix4f pose, int screenWidth,
                                             float centerX, float centerY, float spanWidth, float lineHeight,
                                             float alpha, float age, float smoothExp, float eclipseCover,
                                             int primaryRgb, int secondaryRgb, int coreRgb,
                                             WishEffectPalette.WhisperMotif motif) {
        float innerGap = spanWidth * 0.5F + 16F;
        float extraWing = (motif != WishEffectPalette.WhisperMotif.NONE ? 56F : 42F) + eclipseCover * 24F;
        float outerSpan = Math.min(screenWidth * 0.5F - 14F, innerGap + smoothExp * extraWing);

        int clearCol = argb(0F, primaryRgb);
        int midCol = argb(alpha * 0.72F, primaryRgb);
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);

        if (outerSpan > innerGap + 4F) {
            float midX = (innerGap + outerSpan) * 0.52F;
            quadGrad(vertices, pose, centerX - outerSpan, centerY - 0.5F, centerX - midX, centerY + 0.5F,
                    clearCol, clearCol, midCol, midCol);
            quadGrad(vertices, pose, centerX - midX, centerY - 0.5F, centerX - innerGap, centerY + 0.5F,
                    midCol, midCol, brightCol, brightCol);
            quadGrad(vertices, pose, centerX + innerGap, centerY - 0.5F, centerX + midX, centerY + 0.5F,
                    brightCol, brightCol, midCol, midCol);
            quadGrad(vertices, pose, centerX + midX, centerY - 0.5F, centerX + outerSpan, centerY + 0.5F,
                    midCol, midCol, clearCol, clearCol);

            drawPixelStar(vertices, pose, centerX - innerGap - 3F, centerY, 2.6F, brightCol, haloCol);
            drawPixelStar(vertices, pose, centerX + innerGap + 3F, centerY, 2.6F, brightCol, haloCol);
        }

        MotifRenderer renderer = MOTIF_RENDERERS.get(motif);
        if (renderer != null) {
            renderer.render(vertices, pose, centerX, centerY, lineHeight, outerSpan, alpha, age, smoothExp,
                    primaryRgb, secondaryRgb, coreRgb);
        }
    }

    private static void drawSovereignMotif(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                           float lineHeight, float outerSpan, float alpha, float age,
                                           float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        for (int i = 0; i < 12; i++) {
            double angle = Math.TAU * i / 12 + age * 0.009;
            drawPixelStar(vertices, pose, centerX + (float) Math.cos(angle) * 17F * smoothExp,
                    centerY - lineHeight * 0.85F - 6F + (float) Math.sin(angle) * 4F,
                    (i % 3 == 0 ? 2.2F : 1.2F) * smoothExp, brightCol, haloCol);
        }
        drawPixelStar(vertices, pose, centerX, centerY - lineHeight * 0.85F - 6F, 4F * smoothExp, brightCol, haloCol);
    }

    private static void drawStarFlareMotif(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                           float lineHeight, float outerSpan, float alpha, float age,
                                           float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        int brightCol = argb(alpha * 0.95F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        float crestY = centerY - lineHeight * 0.72F - 5F;
        drawPixelStar(vertices, pose, centerX, crestY, 3.6F * smoothExp, brightCol, haloCol);
    }

    private static void drawSpectralMotifPlaceholder(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                                     float lineHeight, float outerSpan, float alpha, float age,
                                                     float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        drawStarFlareMotif(vertices, pose, centerX, centerY, lineHeight, outerSpan, alpha, age, smoothExp,
                primaryRgb, secondaryRgb, coreRgb);
    }

    private static void drawEquinoxScalesMotif(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                               float lineHeight, float outerSpan, float alpha, float age,
                                               float smoothExp, int primaryRgb, int secondaryRgb, int coreRgb) {
        float crestY = centerY - lineHeight * 0.72F - 7F;
        int goldCol = argb(alpha * 0.90F, primaryRgb);
        int coreCol = argb(alpha * 0.98F, coreRgb);
        int haloCol = argb(alpha * 0.45F, secondaryRgb);
        int clearCol = argb(0F, primaryRgb);

        float barHalf = 22F * smoothExp;
        quadGrad(vertices, pose, centerX - barHalf, crestY - 0.5F, centerX, crestY + 0.5F,
                clearCol, clearCol, goldCol, goldCol);
        quadGrad(vertices, pose, centerX, crestY - 0.5F, centerX + barHalf, crestY + 0.5F,
                goldCol, goldCol, clearCol, clearCol);
        solidQuad(vertices, pose, centerX - 0.5F, crestY - 5F * smoothExp, centerX + 0.5F, crestY + 3.5F * smoothExp, coreCol);
        drawPixelStar(vertices, pose, centerX, crestY, 3.8F * smoothExp, coreCol, haloCol);

        float damp = (float) Math.exp(-age * 0.13);
        float tilt = Mth.cos(age * 0.28F) * 3.8F * damp;

        float panOffsetX = Math.max(outerSpan - 6F, 24F);
        drawScalePan(vertices, pose, centerX - panOffsetX, centerY + tilt, alpha * smoothExp, goldCol, coreCol);
        drawScalePan(vertices, pose, centerX + panOffsetX, centerY - tilt, alpha * smoothExp, goldCol, coreCol);
    }

    private static void drawScalePan(VertexConsumer vertices, Matrix4f pose, float panX, float panY,
                                     float alpha, int goldCol, int coreCol) {
        if (alpha <= 0.05F) return;
        solidQuad(vertices, pose, panX - 0.5F, panY - 3.5F, panX + 0.5F, panY + 2.5F, goldCol);
        solidQuad(vertices, pose, panX - 4.0F, panY + 2.5F, panX + 4.0F, panY + 3.5F, coreCol);
        solidQuad(vertices, pose, panX - 2.5F, panY + 3.5F, panX + 2.5F, panY + 4.5F, goldCol);
        solidQuad(vertices, pose, panX - 1.0F, panY - 1.0F, panX + 1.0F, panY + 1.0F, coreCol);
    }

    private static void drawAnamorphicStarFlare(VertexConsumer vertices, Matrix4f pose, int screenWidth,
                                                float centerX, float centerY, float age, float alpha,
                                                int primaryRgb, int coreRgb) {
        float in = Mth.clamp(age / 5.0F, 0F, 1F);
        float out = 1F - Mth.clamp((age - 5.0F) / 25.0F, 0F, 1F);
        float intensity = in * out * out * alpha;
        if (intensity <= 0.015F) return;

        float flareHalfWidth = screenWidth * (0.14F + 0.30F * (1F - (1F - in) * (1F - in)));
        float auraHalfHeight = 5.5F * intensity + 1.5F;

        int coreBright = argb(intensity * 0.95F, coreRgb);
        int coreClear = argb(0F, coreRgb);
        int auraCenter = argb(intensity * 0.42F, primaryRgb);
        int auraClear = argb(0F, primaryRgb);

        drawFeatheredDiamondBand(vertices, pose, centerX, centerY, flareHalfWidth, auraHalfHeight, auraCenter, auraClear);
        quadGrad(vertices, pose, centerX - flareHalfWidth, centerY - 0.6F, centerX, centerY + 0.6F,
                coreClear, coreClear, coreBright, coreBright);
        quadGrad(vertices, pose, centerX, centerY - 0.6F, centerX + flareHalfWidth, centerY + 0.6F,
                coreBright, coreBright, coreClear, coreClear);
        drawPixelStar(vertices, pose, centerX, centerY, 7.5F * intensity + 2.0F, coreBright, auraCenter);
    }

    private static void drawStardustMotes(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                          float spanWidth, float lineHeight, float alpha, float fadeOutProgress,
                                          float time, int primaryRgb, int secondaryRgb, int coreRgb,
                                          boolean relicGranted) {
        int baseCount = relicGranted ? 16 : 11;
        int count = baseCount;
        if (fadeOutProgress > 0.05F) {
            count += 6;
        }
        float halfSpan = spanWidth * 0.54F + 14F;

        for (int i = 0; i < count; i++) {
            float seed = (i * 0.61803399F) % 1.0F;
            float period = 52F + (i % 5) * 14F;
            float progress = ((time / period) + seed) % 1.0F;
            float fade = 1F;
            if (progress < 0.22F) {
                fade = progress / 0.22F;
            } else if (progress > 0.68F) {
                fade = 1F - (progress - 0.68F) / 0.32F;
            }
            fade = fade * fade * (3F - 2F * fade);

            float moteAlpha = alpha * fade * (relicGranted ? 0.85F : 0.68F);
            if (fadeOutProgress > 0.05F && i >= baseCount) {
                moteAlpha = (1F - fadeOutProgress) * (0.4F + 0.6F * fadeOutProgress) * 1.15F;
            }
            if (moteAlpha <= 0.03F) continue;

            float xNorm = ((i * 0.3719F + 0.13F) % 1.0F) * 2F - 1F;
            float moteX = centerX + xNorm * halfSpan + Mth.sin(progress * Mth.TWO_PI + seed * 9F) * 2.5F;
            float moteY = centerY + lineHeight * 0.55F - progress * (lineHeight * 1.35F + 14F);
            int rgb;
            if (i % 3 == 0) {
                rgb = coreRgb;
            } else if (i % 3 == 1) {
                rgb = primaryRgb;
            } else {
                rgb = secondaryRgb;
            }

            if (i % 4 == 0) {
                drawPixelStar(vertices, pose, moteX, moteY, 2.2F, argb(moteAlpha, rgb), argb(moteAlpha * 0.45F, primaryRgb));
            } else {
                float size = i % 2 == 0 ? 0.9F : 0.6F;
                solidQuad(vertices, pose, moteX - size, moteY - size, moteX + size, moteY + size, argb(moteAlpha, rgb));
            }
        }
    }

    private static void drawFeatheredDiamondBand(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                                 float halfWidth, float halfHeight, int centerCol, int edgeCol) {
        quadGrad(vertices, pose, centerX - halfWidth, centerY - halfHeight, centerX, centerY,
                edgeCol, edgeCol, centerCol, edgeCol);
        quadGrad(vertices, pose, centerX, centerY - halfHeight, centerX + halfWidth, centerY,
                edgeCol, centerCol, edgeCol, edgeCol);
        quadGrad(vertices, pose, centerX - halfWidth, centerY, centerX, centerY + halfHeight,
                edgeCol, edgeCol, edgeCol, centerCol);
        quadGrad(vertices, pose, centerX, centerY, centerX + halfWidth, centerY + halfHeight,
                centerCol, edgeCol, edgeCol, edgeCol);
    }

    private static void drawPixelStar(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY,
                                      float arm, int coreCol, int haloCol) {
        if (arm <= 0.5F) return;
        solidQuad(vertices, pose, centerX - arm, centerY - 0.5F, centerX + arm, centerY + 0.5F, haloCol);
        solidQuad(vertices, pose, centerX - 0.5F, centerY - arm, centerX + 0.5F, centerY + arm, haloCol);
        float inner = Math.max(0.8F, arm * 0.45F);
        solidQuad(vertices, pose, centerX - inner, centerY - 0.5F, centerX + inner, centerY + 0.5F, coreCol);
        solidQuad(vertices, pose, centerX - 0.5F, centerY - inner, centerX + 0.5F, centerY + inner, coreCol);
    }

    private static int argb(float alpha, int rgb) {
        int alphaByte = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        return FastColor.ARGB32.color(alphaByte, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    private static void solidQuad(VertexConsumer vertices, Matrix4f pose, float x0, float y0, float x1, float y1, int argb) {
        vertices.addVertex(pose, x0, y0, 0F).setColor(argb);
        vertices.addVertex(pose, x0, y1, 0F).setColor(argb);
        vertices.addVertex(pose, x1, y1, 0F).setColor(argb);
        vertices.addVertex(pose, x1, y0, 0F).setColor(argb);
    }

    private static void quadGrad(VertexConsumer vertices, Matrix4f pose, float x0, float y0, float x1, float y1,
                                 int topLeft, int bottomLeft, int bottomRight, int topRight) {
        vertices.addVertex(pose, x0, y0, 0F).setColor(topLeft);
        vertices.addVertex(pose, x0, y1, 0F).setColor(bottomLeft);
        vertices.addVertex(pose, x1, y1, 0F).setColor(bottomRight);
        vertices.addVertex(pose, x1, y0, 0F).setColor(topRight);
    }

    @FunctionalInterface
    public interface MotifRenderer {

        void render(VertexConsumer vertices, Matrix4f pose, float centerX, float centerY, float lineHeight,
                    float outerSpan, float alpha, float age, float smoothExp,
                    int primaryRgb, int secondaryRgb, int coreRgb);
    }
}
