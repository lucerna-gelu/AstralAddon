package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

public class StarfieldTooltipText {

    private static final String STARFIELD_MARKER = AstralAddon.key("starfield_tooltip_title").toString();
    private static final String DIVINE_MARKER = AstralAddon.key("divine_tooltip_title").toString();
    private static final long STARFIELD_PERIOD_MS = 18_000L;
    private static final long DIVINE_PERIOD_MS = 9_500L;

    private static final TitleMote[] DIVINE_MOTES = {
            new TitleMote(0.06F, 0.10F, 3100F, 0xFFF5D4, true),
            new TitleMote(0.22F, 0.62F, 2600F, 0xFFFFFF, false),
            new TitleMote(0.38F, 0.31F, 3500F, 0xDCEFFF, true),
            new TitleMote(0.54F, 0.84F, 2800F, 0xFFF2C8, false),
            new TitleMote(0.71F, 0.45F, 3300F, 0xFFFFFF, true),
            new TitleMote(0.86F, 0.18F, 2700F, 0xDCEFFF, false),
            new TitleMote(0.98F, 0.72F, 3600F, 0xFFF5D4, true),
    };

    private static ShaderInstance starfieldShader;
    private static ShaderInstance divineShader;

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("tooltip_starfield"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> starfieldShader = loaded);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("tooltip_divine"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> divineShader = loaded);
    }

    public static Component mark(Component title) {
        return title.copy().withStyle(style -> style.withInsertion(STARFIELD_MARKER));
    }

    public static Component markDivine(Component title) {
        return title.copy().withStyle(style -> style.withInsertion(DIVINE_MARKER));
    }

    public static boolean render(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                 MultiBufferSource.BufferSource buffers) {
        if (hasMarker(text, DIVINE_MARKER)) {
            return renderDivine(text, font, x, y, pose, buffers);
        }
        if (hasMarker(text, STARFIELD_MARKER)) {
            return renderStarfield(text, font, x, y, pose, buffers);
        }
        return false;
    }

    private static boolean renderStarfield(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                           MultiBufferSource.BufferSource buffers) {
        ShaderInstance shader = starfieldShader;
        if (shader == null) return false;
        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0F).invert();
        float phase = (Util.getMillis() % STARFIELD_PERIOD_MS) / (float) STARFIELD_PERIOD_MS;
        drawShaderMasked(text, font, x, y, pose, buffers, "astraladdon:tooltip_starfield", shader, textSpace, phase);
        return true;
    }

    private static boolean renderDivine(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                        MultiBufferSource.BufferSource buffers) {
        ShaderInstance shader = divineShader;
        if (shader == null) return false;

        long millis = Util.getMillis();
        int textW = font.width(text);
        float breathe = 0.5F + 0.5F * Mth.sin(millis * 0.0028F);
        float phase = (millis % DIVINE_PERIOD_MS) / (float) DIVINE_PERIOD_MS;

        drawDivineBacklight(buffers, pose, x, y, textW, breathe);
        buffers.endLastBatch();

        FormattedCharSequence plain = sink -> text.accept(
                (index, style, codePoint) -> sink.accept(index, style.withColor(0xFFFFFF), codePoint));
        float ghostShift = 0.90F + 0.55F * breathe;
        int ghostSideCol = FastColor.ARGB32.color(Math.round((0.18F + 0.12F * (1F - breathe)) * 255F), 214, 236, 255);
        int ghostUpCol = FastColor.ARGB32.color(Math.round((0.14F + 0.08F * breathe) * 255F), 255, 244, 212);
        int haloGoldCol = FastColor.ARGB32.color(Math.round((0.28F + 0.10F * breathe) * 255F), 255, 236, 186);

        font.drawInBatch(plain, x - ghostShift, y - 0.15F, ghostSideCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x + ghostShift, y - 0.15F, ghostSideCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y - 0.75F - 0.35F * breathe, ghostUpCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        font.drawInBatch(plain, x - 0.60F, y, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x + 0.60F, y, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y - 0.55F, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y + 0.55F, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        buffers.endLastBatch();

        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0F).invert();
        drawShaderMasked(text, font, x, y, pose, buffers, "astraladdon:tooltip_divine", shader, textSpace, phase);

        drawDivineTitleMotes(buffers, pose, x, y, textW, millis);
        buffers.endLastBatch();
        return true;
    }

    private static void drawDivineBacklight(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                            float x, float y, int textW, float breathe) {
        VertexConsumer vertices = buffers.getBuffer(RenderType.gui());
        float cx = x + textW * 0.5F;
        float cy = y + 4.0F;
        float halfW = textW * 0.56F + 4.0F;
        float halfH = 5.4F;
        int centerCol = FastColor.ARGB32.color(Math.round((0.16F + 0.07F * breathe) * 255F), 255, 245, 214);
        int edgeCol = FastColor.ARGB32.color(0, 220, 236, 255);

        quadGrad(vertices, pose, cx - halfW, cy - halfH, cx, cy, edgeCol, edgeCol, centerCol, edgeCol);
        quadGrad(vertices, pose, cx, cy - halfH, cx + halfW, cy, edgeCol, centerCol, edgeCol, edgeCol);
        quadGrad(vertices, pose, cx - halfW, cy, cx, cy + halfH, edgeCol, edgeCol, edgeCol, centerCol);
        quadGrad(vertices, pose, cx, cy, cx + halfW, cy + halfH, centerCol, edgeCol, edgeCol, edgeCol);
    }

    private static void drawDivineTitleMotes(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                             float x, float y, int textW, long millis) {
        VertexConsumer vertices = buffers.getBuffer(RenderType.gui());
        for (TitleMote mote : DIVINE_MOTES) {
            float progress = ((millis / mote.periodMs) + mote.phaseOffset) % 1.0F;
            float fade = progress < 0.25F ? (progress / 0.25F)
                    : (progress > 0.65F ? (1F - (progress - 0.65F) / 0.35F) : 1F);
            fade = fade * fade * (3F - 2F * fade);
            if (fade <= 0.03F) continue;

            float moteX = x - 1.5F + mote.xFrac * (textW + 3.0F)
                    + Mth.sin(progress * Mth.TWO_PI + mote.phaseOffset * 6F) * 1.0F;
            float moteY = y + 7.2F - progress * 8.6F;
            int r = (mote.rgb >> 16) & 0xFF;
            int g = (mote.rgb >> 8) & 0xFF;
            int b = mote.rgb & 0xFF;

            if (mote.star) {
                float twinkle = 0.72F + 0.28F * Mth.sin(millis * 0.012F + mote.phaseOffset * 12F);
                float alpha = fade * twinkle;
                float arm = 1.65F + 0.65F * twinkle;
                int coreCol = FastColor.ARGB32.color(Math.round(alpha * 245F), 255, 255, 255);
                int rayCol = FastColor.ARGB32.color(Math.round(alpha * 145F), r, g, b);
                solidQuad(vertices, pose, moteX - arm, moteY - 0.32F, moteX + arm, moteY + 0.32F, rayCol);
                solidQuad(vertices, pose, moteX - 0.32F, moteY - arm, moteX + 0.32F, moteY + arm, rayCol);
                solidQuad(vertices, pose, moteX - 0.55F, moteY - 0.55F, moteX + 0.55F, moteY + 0.55F, coreCol);
            } else {
                int dotCol = FastColor.ARGB32.color(Math.round(fade * 195F), r, g, b);
                solidQuad(vertices, pose, moteX - 0.48F, moteY - 0.48F, moteX + 0.48F, moteY + 0.48F, dotCol);
            }
        }
    }

    private static void solidQuad(VertexConsumer vertices, Matrix4f pose, float x0, float y0, float x1, float y1, int argb) {
        vertices.addVertex(pose, x0, y0, 0F).setColor(argb);
        vertices.addVertex(pose, x0, y1, 0F).setColor(argb);
        vertices.addVertex(pose, x1, y1, 0F).setColor(argb);
        vertices.addVertex(pose, x1, y0, 0F).setColor(argb);
    }

    private static void quadGrad(VertexConsumer vertices, Matrix4f pose, float x0, float y0, float x1, float y1,
                                 int topLeft, int botLeft, int botRight, int topRight) {
        vertices.addVertex(pose, x0, y0, 0F).setColor(topLeft);
        vertices.addVertex(pose, x0, y1, 0F).setColor(botLeft);
        vertices.addVertex(pose, x1, y1, 0F).setColor(botRight);
        vertices.addVertex(pose, x1, y0, 0F).setColor(topRight);
    }

    private static void drawShaderMasked(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                         MultiBufferSource.BufferSource buffers, String renderTypeName,
                                         ShaderInstance activeShader, Matrix4f textSpace, float phase) {
        Map<RenderType, RenderType> glyphBatches = new IdentityHashMap<>();
        MultiBufferSource masked = type -> type.format() == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP
                ? buffers.getBuffer(glyphBatches.computeIfAbsent(type,
                        glyphType -> mask(renderTypeName, glyphType, activeShader, textSpace, phase)))
                : buffers.getBuffer(type);
        FormattedCharSequence white = sink -> text.accept(
                (index, style, codePoint) -> sink.accept(index, style.withColor(0xFFFFFF), codePoint));
        try {
            font.drawInBatch(white, x, y, -1, true, pose, masked, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        } finally {
            buffers.endLastBatch();
        }
    }

    private static boolean hasMarker(FormattedCharSequence text, String marker) {
        return !text.accept((index, style, codePoint) -> !marker.equals(style.getInsertion()));
    }

    private static RenderType mask(String name, RenderType glyphType, ShaderInstance activeShader,
                                   Matrix4f textSpace, float phase) {
        return new RenderType(name, glyphType.format(), glyphType.mode(),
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
                    activeShader.safeGetUniform("MaskMode").set(maskMode);
                    activeShader.safeGetUniform("TextSpace").set(textSpace);
                    activeShader.safeGetUniform("Phase").set(phase);
                    RenderSystem.setShader(() -> activeShader);
                }, glyphType::clearRenderState) {};
    }

    private record TitleMote(float xFrac, float phaseOffset, float periodMs, int rgb, boolean star) {}
}
