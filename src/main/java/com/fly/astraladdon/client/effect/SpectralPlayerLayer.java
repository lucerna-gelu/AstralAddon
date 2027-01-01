package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class SpectralPlayerLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final int ICE = 0xC6ECFF;
    private static final int LILAC = 0xBCB4FF;
    private static final RenderType VEIL = RenderType.create(AstralAddon.key("spectral_veil").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 32768, false, false,
            RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());
    private static final int[] AXES = {1, 2, 4};

    // The particle target is cleared after the entity pass in Fabulous graphics;
    // capture rendered players here and emit their boxes during the particle stage.
    private static final List<Sample> SAMPLES = new ArrayList<>();
    private static boolean capturing;

    public SpectralPlayerLayer(PlayerRenderer renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float stride, float speed, float partial, float age, float yaw, float pitch) {
        if (!capturing) return;
        SpectralTraces.Echo echo = SpectralTraces.echo(player, partial);
        if (echo == null || echo.light() < 0.02F || player.isInvisible() || player.isSpectator()) return;
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 translation = player.getPosition(partial).subtract(player.position());
        addBox(player.getBoundingBox().move(translation), camera.getPosition(), echo);
    }

    static void beginFrame() {
        SAMPLES.clear();
        capturing = true;
    }

    static void endCapture() {
        capturing = false;
    }

    static void clear() {
        SAMPLES.clear();
        capturing = false;
    }

    static boolean hasSamples() {
        return !SAMPLES.isEmpty();
    }

    static void addBox(AABB worldBox, Vec3 eye, SpectralTraces.Echo echo) {
        double distance = worldBox.getCenter().distanceToSqr(eye);
        if (distance > 32.0D * 32.0D || worldBox.contains(eye) || echo.light() < 0.01F) return;
        SAMPLES.add(new Sample(corners(worldBox.move(eye.scale(-1.0D))), echo, distance < 16.0D * 16.0D));
    }

    static void draw(MultiBufferSource.BufferSource buffers, Vec3 right, Vec3 up) {
        for (boolean through : new boolean[]{false, true}) {
            RenderType type = through ? VEIL : GuidingStarEffects.STARLIGHT_STARS;
            VertexConsumer lines = buffers.getBuffer(type);
            for (Sample sample : SAMPLES) {
                SpectralTraces.Echo echo = sample.echo;
                if ((sample.near && echo.through()) != through) continue;
                float light = echo.light();
                outline(lines, sample, right, up, echo.offsetA(), light, ICE);
                if (echo.split() && sample.near) {
                    outline(lines, sample, right, up, echo.offsetB(), light * 0.78F, LILAC);
                }
            }
            buffers.endBatch(type);
        }
        clear();
    }

    private static Vec3[] corners(AABB box) {
        Vec3[] corners = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vec3(
                    (i & 1) == 0 ? box.minX : box.maxX,
                    (i & 2) == 0 ? box.minY : box.maxY,
                    (i & 4) == 0 ? box.minZ : box.maxZ);
        }
        return corners;
    }

    private static void outline(VertexConsumer lines, Sample sample, Vec3 right, Vec3 up,
                                Vec3 offset, float alpha, int tint) {
        Vec3[] points = sample.corners;
        for (int i = 0; i < 8; i++) {
            Vec3 from = points[i].add(offset);
            for (int axis : AXES) {
                if ((i & axis) != 0) continue;
                ConstellationRenderer.spectralConnection(lines, from, points[i | axis].add(offset),
                        tint, alpha, sample.near);
            }
            ConstellationRenderer.spectralCorner(lines, from, right, up,
                    sample.near ? 0.061D : 0.075D, tint, Math.min(1.0F, alpha * 1.18F), sample.near);
        }
    }

    private record Sample(Vec3[] corners, SpectralTraces.Echo echo, boolean near) {}
}
