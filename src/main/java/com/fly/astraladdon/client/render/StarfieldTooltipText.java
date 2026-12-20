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
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

public final class StarfieldTooltipText {
    private static final String TITLE_MARKER = AstralAddon.key("starfield_tooltip_title").toString();
    private static final long FLOW_PERIOD_MS = 18_000;
    private static ShaderInstance shader;

    private StarfieldTooltipText() {}

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("tooltip_starfield"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> shader = loaded);
    }

    public static Component mark(Component title) {
        // The metadata survives tooltip wrapping and keeps the original font and glyph advances.
        return title.copy().withStyle(style -> style.withInsertion(TITLE_MARKER));
    }

    public static boolean render(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                 MultiBufferSource.BufferSource buffers) {
        ShaderInstance starfield = shader;
        if (starfield == null || text.accept((index, style, codePoint) -> !TITLE_MARKER.equals(style.getInsertion()))) {
            return false;
        }

        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0).invert();
        float phase = (Util.getMillis() % FLOW_PERIOD_MS) / (float) FLOW_PERIOD_MS;
        Map<RenderType, RenderType> glyphBatches = new IdentityHashMap<>();
        MultiBufferSource masked = type -> type.format() == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
                ? buffers.getBuffer(glyphBatches.computeIfAbsent(type,
                        glyphType -> mask(glyphType, starfield, textSpace, phase)))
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

    private static RenderType mask(RenderType glyphType, ShaderInstance starfield, Matrix4f textSpace, float phase) {
        // Reuse the glyph atlas and blend state selected by the font renderer, including custom fonts.
        return new RenderType("astraladdon:tooltip_starfield", glyphType.format(), glyphType.mode(),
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
                    starfield.safeGetUniform("MaskMode").set(maskMode);
                    starfield.safeGetUniform("TextSpace").set(textSpace);
                    starfield.safeGetUniform("Phase").set(phase);
                    RenderSystem.setShader(() -> starfield);
                }, glyphType::clearRenderState) {};
    }
}
