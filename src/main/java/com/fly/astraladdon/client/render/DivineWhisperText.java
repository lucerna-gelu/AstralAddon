package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Shader-driven pure-pixel divine typography for celestial whispers ("孩子，上前", "别害怕",
 * "说出你的愿望", "你渴望公正") using Minecraft's native Font with sculpted starlight relief,
 * continuous cross-banner specular sheen, and Relic-matched accent tinting.
 */
public final class DivineWhisperText {
    private static final long FLOW_PERIOD_MS = 14_000;
    public static final int NEUTRAL_ACCENT_RGB = 0xB4D6FF;
    public static final int NEUTRAL_CORE_RGB = 0xFFFFFF;
    private static ShaderInstance shader;

    private DivineWhisperText() {}

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("divine_whisper"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> shader = loaded);
    }

    public static boolean isReady() {
        return shader != null;
    }

    /** Renders a full component with neutral sacred white/silver relief. */
    public static boolean render(Component component, Font font, float x, float y, float alpha,
                                 Matrix4f pose, MultiBufferSource.BufferSource buffers) {
        return renderSegment(component.getVisualOrderText(), font, x, y, x, Math.max(12F, font.width(component)),
                alpha, NEUTRAL_ACCENT_RGB, NEUTRAL_CORE_RGB, 0.0F, pose, buffers);
    }

    /**
     * Renders a single glyph (or substring) at {@code (drawX, drawY)} while keeping shader {@code TextSpace}
     * anchored at {@code bannerOriginX} across {@code bannerSpanW}, so the sweeping specular sheen flows
     * continuously across spaced/animated individual characters as one unified sacred inscription.
     */
    public static boolean renderGlyph(String glyph, Font font, float drawX, float drawY,
                                      float bannerOriginX, float bannerSpanW, float alpha,
                                      int accentRgb, int coreRgb, float relicBoost,
                                      Matrix4f pose, MultiBufferSource.BufferSource buffers) {
        if (glyph.isEmpty()) return true;
        return renderSegment(Component.literal(glyph).getVisualOrderText(), font, drawX, drawY,
                bannerOriginX, bannerSpanW, alpha, accentRgb, coreRgb, relicBoost, pose, buffers);
    }

    private static boolean renderSegment(FormattedCharSequence text, Font font, float drawX, float drawY,
                                         float bannerOriginX, float bannerSpanW, float alpha,
                                         int accentRgb, int coreRgb, float relicBoost,
                                         Matrix4f pose, MultiBufferSource.BufferSource buffers) {
        ShaderInstance divine = shader;
        if (divine == null || alpha <= 0.01F) {
            return false;
        }
        Matrix4f textSpace = new Matrix4f(pose).translate(bannerOriginX, drawY, 0F).invert();
        float phase = (Util.getMillis() % FLOW_PERIOD_MS) / (float) FLOW_PERIOD_MS;
        float clampedAlpha = Mth.clamp(alpha, 0F, 1F);
        float spanW = Math.max(12F, bannerSpanW);
        float spanH = Math.max(8F, font.lineHeight);

        Map<RenderType, RenderType> glyphBatches = new IdentityHashMap<>();
        MultiBufferSource masked = type -> type.format() == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
                ? buffers.getBuffer(glyphBatches.computeIfAbsent(type,
                        glyphType -> mask(glyphType, divine, textSpace, phase, clampedAlpha,
                                accentRgb, coreRgb, spanW, spanH, relicBoost)))
                : buffers.getBuffer(type);
        FormattedCharSequence white = sink -> text.accept(
                (index, style, codePoint) -> sink.accept(index, style.withColor(0xFFFFFF), codePoint));
        try {
            font.drawInBatch(white, drawX, drawY, -1, true, pose, masked, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        } finally {
            buffers.endLastBatch();
        }
        return true;
    }

    private static RenderType mask(RenderType glyphType, ShaderInstance divine, Matrix4f textSpace,
                                   float phase, float alpha, int accentRgb, int coreRgb,
                                   float spanW, float spanH, float relicBoost) {
        return new RenderType("astraladdon:divine_whisper", glyphType.format(), glyphType.mode(),
                glyphType.bufferSize(), false, glyphType.sortOnUpload(), () -> {
                    glyphType.setupRenderState();
                    ShaderInstance glyphShader = RenderSystem.getShader();
                    String shaderName = glyphShader == null ? "" : glyphShader.getName();
                    int maskMode = 0;
                    if (shaderName.contains("text_intensity")) {
                        maskMode = 1;
                    } else if (shaderName.contains("text_sdf_fill")) {
                        maskMode = 2;
                    }
                    divine.safeGetUniform("MaskMode").set(maskMode);
                    divine.safeGetUniform("TextSpace").set(textSpace);
                    divine.safeGetUniform("Phase").set(phase);
                    divine.safeGetUniform("Alpha").set(alpha);
                    divine.safeGetUniform("AccentColor").set(
                            ((accentRgb >> 16) & 0xFF) / 255F,
                            ((accentRgb >> 8) & 0xFF) / 255F,
                            (accentRgb & 0xFF) / 255F);
                    divine.safeGetUniform("CoreColor").set(
                            ((coreRgb >> 16) & 0xFF) / 255F,
                            ((coreRgb >> 8) & 0xFF) / 255F,
                            (coreRgb & 0xFF) / 255F);
                    divine.safeGetUniform("TextSpan").set(spanW, spanH);
                    divine.safeGetUniform("RelicBoost").set(relicBoost);
                    RenderSystem.setShader(() -> divine);
                }, glyphType::clearRenderState) {};
    }
}
