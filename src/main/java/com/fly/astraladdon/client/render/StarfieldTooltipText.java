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

public final class StarfieldTooltipText {
    private static final String STARFIELD_MARKER = AstralAddon.key("starfield_tooltip_title").toString();
    private static final String DIVINE_MARKER = AstralAddon.key("divine_tooltip_title").toString();
    private static final long STARFIELD_PERIOD_MS = 18_000;
    private static final long DIVINE_PERIOD_MS = 9_500;
    private static ShaderInstance starfieldShader;
    private static ShaderInstance divineShader;

    // 7 deterministic sacred starlight motes gently rising & twinkling around Radiant (辉耀) item titles
    private static final TitleMote[] DIVINE_MOTES = {
            new TitleMote(0.06F, 0.10F, 3100F, 0xFFF5D4, true),
            new TitleMote(0.22F, 0.62F, 2600F, 0xFFFFFF, false),
            new TitleMote(0.38F, 0.31F, 3500F, 0xDCEFFF, true),
            new TitleMote(0.54F, 0.84F, 2800F, 0xFFF2C8, false),
            new TitleMote(0.71F, 0.45F, 3300F, 0xFFFFFF, true),
            new TitleMote(0.86F, 0.18F, 2700F, 0xDCEFFF, false),
            new TitleMote(0.98F, 0.72F, 3600F, 0xFFF5D4, true),
    };

    private StarfieldTooltipText() {}

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("tooltip_starfield"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> starfieldShader = loaded);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), AstralAddon.key("tooltip_divine"),
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP), loaded -> divineShader = loaded);
    }

    /** Minghui (明辉) chapter equipment title style: flowing night-sky nebula & stars. */
    public static Component mark(Component title) {
        return title.copy().withStyle(style -> style.withInsertion(STARFIELD_MARKER));
    }

    /** Huiyao (辉耀) chapter equipment title style: luminous divine white-gold halo, astral ghosting & rising star motes. */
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
        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0).invert();
        float phase = (Util.getMillis() % STARFIELD_PERIOD_MS) / (float) STARFIELD_PERIOD_MS;
        drawShaderMasked(text, font, x, y, pose, buffers, "astraladdon:tooltip_starfield", shader, textSpace, phase);
        return true;
    }

    /**
     * Renders Huiyao (辉耀) divine equipment titles with unmistakably holy presence at 8px tooltip scale:
     * 1. Soft feathered warm-white backlight radiance band illuminating the dark tooltip canvas behind the title;
     * 2. Close incandescent bloom halo + gentle breathing horizontal/upward astral ghosting ("重影");
     * 3. Crisp shader-driven luminous white-gold sweeping core strokes;
     * 4. Miniature twinkling four-point stars & rising starlight motes drifting softly off the divine name!
     */
    private static boolean renderDivine(FormattedCharSequence text, Font font, int x, int y, Matrix4f pose,
                                        MultiBufferSource.BufferSource buffers) {
        ShaderInstance shader = divineShader;
        if (shader == null) return false;

        long millis = Util.getMillis();
        int textW = font.width(text);
        float breathe = 0.5F + 0.5F * Mth.sin(millis * 0.0028F);
        float phase = (millis % DIVINE_PERIOD_MS) / (float) DIVINE_PERIOD_MS;

        // Layer 1: Soft feathered sacred backlight radiance behind the title
        drawDivineBacklight(buffers, pose, x, y, textW, breathe);
        buffers.endLastBatch();

        // Layer 2: Breathing astral ghosting ("重影") + tight incandescent divine bloom halo
        FormattedCharSequence plain = sink -> text.accept(
                (index, style, codePoint) -> sink.accept(index, style.withColor(0xFFFFFF), codePoint));
        float ghostShift = 0.90F + 0.55F * breathe;
        int ghostSideCol = FastColor.ARGB32.color(Math.round((0.18F + 0.12F * (1F - breathe)) * 255F), 214, 236, 255);
        int ghostUpCol = FastColor.ARGB32.color(Math.round((0.14F + 0.08F * breathe) * 255F), 255, 244, 212);
        int haloGoldCol = FastColor.ARGB32.color(Math.round((0.28F + 0.10F * breathe) * 255F), 255, 236, 186);

        // Breathing horizontal & upward spirit afterimages (重影)
        font.drawInBatch(plain, x - ghostShift, y - 0.15F, ghostSideCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x + ghostShift, y - 0.15F, ghostSideCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y - 0.75F - 0.35F * breathe, ghostUpCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);

        // Tight 4-way incandescent halo around the strokes
        font.drawInBatch(plain, x - 0.60F, y, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x + 0.60F, y, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y - 0.55F, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(plain, x, y + 0.55F, haloGoldCol, false, pose, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        buffers.endLastBatch();

        // Layer 3: Core shader-driven radiant white-gold sweeping glyphs
        Matrix4f textSpace = new Matrix4f(pose).translate(x, y, 0).invert();
        drawShaderMasked(text, font, x, y, pose, buffers, "astraladdon:tooltip_divine", shader, textSpace, phase);

        // Layer 4: Rising & twinkling miniature sacred four-point starlight motes around the title
        drawDivineTitleMotes(buffers, pose, x, y, textW, millis);
        buffers.endLastBatch();
        return true;
    }

    private static void drawDivineBacklight(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                            float x, float y, int textW, float breathe) {
        VertexConsumer vc = buffers.getBuffer(RenderType.gui());
        float cx = x + textW * 0.5F;
        float cy = y + 4.0F;
        float halfW = textW * 0.56F + 4.0F;
        float halfH = 5.4F;
        int centerCol = FastColor.ARGB32.color(Math.round((0.16F + 0.07F * breathe) * 255F), 255, 245, 214);
        int edgeCol = FastColor.ARGB32.color(0, 220, 236, 255);

        // 4 feathered quadrants radiating softly from the title center to 0 alpha at edges
        quadGrad(vc, pose, cx - halfW, cy - halfH, cx, cy, edgeCol, edgeCol, centerCol, edgeCol);
        quadGrad(vc, pose, cx, cy - halfH, cx + halfW, cy, edgeCol, centerCol, edgeCol, edgeCol);
        quadGrad(vc, pose, cx - halfW, cy, cx, cy + halfH, edgeCol, edgeCol, edgeCol, centerCol);
        quadGrad(vc, pose, cx, cy, cx + halfW, cy + halfH, centerCol, edgeCol, edgeCol, edgeCol);
    }

    private static void drawDivineTitleMotes(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                             float x, float y, int textW, long millis) {
        VertexConsumer vc = buffers.getBuffer(RenderType.gui());
        for (TitleMote m : DIVINE_MOTES) {
            float u = ((millis / m.periodMs) + m.phaseOffset) % 1.0F;
            float fade = u < 0.25F ? (u / 0.25F) : (u > 0.65F ? (1F - (u - 0.65F) / 0.35F) : 1F);
            fade = fade * fade * (3F - 2F * fade);
            if (fade <= 0.03F) continue;

            float mx = x - 1.5F + m.xFrac * (textW + 3.0F) + Mth.sin(u * Mth.TWO_PI + m.phaseOffset * 6F) * 1.0F;
            float my = y + 7.2F - u * 8.6F;
            int r = (m.rgb >> 16) & 0xFF;
            int g = (m.rgb >> 8) & 0xFF;
            int b = m.rgb & 0xFF;

            if (m.star) {
                float twinkle = 0.72F + 0.28F * Mth.sin(millis * 0.012F + m.phaseOffset * 12F);
                float a = fade * twinkle;
                float arm = 1.65F + 0.65F * twinkle;
                int coreCol = FastColor.ARGB32.color(Math.round(a * 245F), 255, 255, 255);
                int rayCol = FastColor.ARGB32.color(Math.round(a * 145F), r, g, b);
                // Delicate horizontal & vertical starlight spikes + bright center pixel
                solidQuad(vc, pose, mx - arm, my - 0.32F, mx + arm, my + 0.32F, rayCol);
                solidQuad(vc, pose, mx - 0.32F, my - arm, mx + 0.32F, my + arm, rayCol);
                solidQuad(vc, pose, mx - 0.55F, my - 0.55F, mx + 0.55F, my + 0.55F, coreCol);
            } else {
                int dotCol = FastColor.ARGB32.color(Math.round(fade * 195F), r, g, b);
                solidQuad(vc, pose, mx - 0.48F, my - 0.48F, mx + 0.48F, my + 0.48F, dotCol);
            }
        }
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
