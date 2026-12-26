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
 * Shader-driven sacred divine-white starlight typography for celestial voices
 * ("孩子，上前", "别害怕", "说出你的愿望", "你渴望公正"), modeled after {@link StarfieldTooltipText}
 * with a transcendent pearl-white / silver-gold starlight spectrum.
 */
public final class DivineWhisperText {
    private static final long FLOW_PERIOD_MS = 16_000;
    private static ShaderInstance shader;

    private DivineWhisperText() {}

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("divine_whisper"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> shader = loaded);
    }

    public static boolean render(Component component, Font font, float x, float y, float alpha,
                                 Matrix4f pose, MultiBufferSource.BufferSource buffers) {
        ShaderInstance divine = shader;
        if (divine == null || alpha <= 0.01F) {
            return false;
        }
        FormattedCharSequence text = component.getVisualOrderText();
        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0F).invert();
        float phase = (Util.getMillis() % FLOW_PERIOD_MS) / (float) FLOW_PERIOD_MS;
        float clampedAlpha = Mth.clamp(alpha, 0F, 1F);

        Map<RenderType, RenderType> glyphBatches = new IdentityHashMap<>();
        MultiBufferSource masked = type -> type.format() == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
                ? buffers.getBuffer(glyphBatches.computeIfAbsent(type,
                        glyphType -> mask(glyphType, divine, textSpace, phase, clampedAlpha)))
                : buffers.getBuffer(type);
        FormattedCharSequence white = sink -> text.accept(
                (index, style, codePoint) -> sink.accept(index, style.withColor(0xFFFFFF), codePoint));
        try {
            font.drawInBatch(white, x, y, -1, true, pose, masked, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        } finally {
            buffers.endLastBatch();
        }
        return true;
    }

    private static RenderType mask(RenderType glyphType, ShaderInstance divine,
                                   Matrix4f textSpace, float phase, float alpha) {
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
                    RenderSystem.setShader(() -> divine);
                }, glyphType::clearRenderState) {};
    }
}
