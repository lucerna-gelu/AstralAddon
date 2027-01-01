package com.fly.astraladdon.client.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

public class RenderTypesAA {

    public static final ResourceLocation STAR_LINE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/environment/star_line.png");

    public static final RenderType TRIANGLES_DEPTH = positionColor(
            "starlight_triangles_depth", VertexFormat.Mode.TRIANGLES, 16384, false, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType TRIANGLES_XRAY = positionColor(
            "starlight_triangles_xray", VertexFormat.Mode.TRIANGLES, 16384, true, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType QUADS_DEPTH = positionColor(
            "starlight_quads_depth", VertexFormat.Mode.QUADS, 32768, false, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType QUADS_XRAY = positionColor(
            "starlight_quads_xray", VertexFormat.Mode.QUADS, 16384, true, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType PIXEL_STAR_DEPTH = positionTexColor(
            "pixel_star_depth", StellarManaSky.FOUR_POINT_STAR, 4096, false, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType PIXEL_STAR_XRAY = positionTexColor(
            "pixel_star_xray", StellarManaSky.FOUR_POINT_STAR, 4096, true, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType STAR_LINE_DEPTH = positionTexColor(
            "star_line_depth", STAR_LINE_TEXTURE, 8192, false, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType STAR_LINE_XRAY = positionTexColor(
            "star_line_xray", STAR_LINE_TEXTURE, 8192, true, Blending.ADDITIVE_ALPHA, true);

    public static final RenderType ENTITY_TRIANGLES_DEPTH = positionColor(
            "entity_starlight_triangles_depth", VertexFormat.Mode.TRIANGLES, 8192, false, Blending.ADDITIVE_ALPHA, false);

    public static final RenderType ENTITY_QUADS_DEPTH = positionColor(
            "entity_starlight_quads_depth", VertexFormat.Mode.QUADS, 8192, false, Blending.ADDITIVE_ALPHA, false);

    public static final RenderType ENTITY_PIXEL_STAR_DEPTH = positionTexColor(
            "entity_pixel_star_depth", StellarManaSky.FOUR_POINT_STAR, 4096, false, Blending.ADDITIVE_ALPHA, false);

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(TRIANGLES_DEPTH);
        event.registerRenderBuffer(TRIANGLES_XRAY);
        event.registerRenderBuffer(QUADS_DEPTH);
        event.registerRenderBuffer(QUADS_XRAY);
        event.registerRenderBuffer(PIXEL_STAR_DEPTH);
        event.registerRenderBuffer(PIXEL_STAR_XRAY);
        event.registerRenderBuffer(STAR_LINE_DEPTH);
        event.registerRenderBuffer(STAR_LINE_XRAY);
        event.registerRenderBuffer(ENTITY_TRIANGLES_DEPTH);
        event.registerRenderBuffer(ENTITY_QUADS_DEPTH);
        event.registerRenderBuffer(ENTITY_PIXEL_STAR_DEPTH);
    }

    public static RenderType positionColor(String name, VertexFormat.Mode mode, int bufferSize,
                                           boolean throughWalls, Blending blending, boolean particleTarget) {
        RenderTypeBuilder state = RenderTypeBuilder.builder()
                .shader(RenderStateShard.POSITION_COLOR_SHADER)
                .disableTexture()
                .disableDepthMask()
                .disableCull()
                .blend(blending);
        if (throughWalls) {
            state.disableDepth();
        }
        if (particleTarget) {
            state.particleShaderTarget();
        }
        return RenderType.create(AstralAddon.key(name).toString(), DefaultVertexFormat.POSITION_COLOR,
                mode, bufferSize, false, false, state.build());
    }

    public static RenderType positionTexColor(String name, ResourceLocation texture, int bufferSize,
                                              boolean throughWalls, Blending blending, boolean particleTarget) {
        RenderTypeBuilder state = RenderTypeBuilder.builder()
                .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                .atlasTexture(texture)
                .disableDepthMask()
                .disableCull()
                .blend(blending);
        if (throughWalls) {
            state.disableDepth();
        }
        if (particleTarget) {
            state.particleShaderTarget();
        }
        return RenderType.create(AstralAddon.key(name).toString(), DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, bufferSize, false, false, state.build());
    }
}
