package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import java.util.Random;

class GuidingStarDomeRenderer {

    private static final RenderType ASTRAL_DOME = RenderType.create(
            AstralAddon.key("guiding_astral_dome").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    private static final RenderType ASTRAL_DOME_OPAQUE = RenderType.create(
            AstralAddon.key("guiding_astral_dome_opaque").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    private static final int DOME_STAR_COUNT = 1600;
    private static final double DOME_RADIUS = GuidingStarGeometry.DOME_RADIUS;
    private static final DomeStar[] DOME_STARS = buildDomeStars();
    private static final int DOME_LAT = 16;
    private static final int DOME_LON = 32;

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(ASTRAL_DOME);
        event.registerRenderBuffer(ASTRAL_DOME_OPAQUE);
    }

    static float courtyardDomeTargetBlend(GuidingStarGeometry geo, Vec3 pos) {
        float archFade = GuidingStarEffects.smoothstep(-2.0F, 1.8F, (float) geo.pastArch(pos));
        if (archFade <= 0F) return 0F;
        double dx = Math.max(0.0, Math.abs(pos.x - geo.courtyardCenter().x) - GuidingStarGeometry.COURTYARD_HALF);
        double dz = Math.max(0.0, Math.abs(pos.z - geo.courtyardCenter().z) - GuidingStarGeometry.COURTYARD_HALF);
        double dy = Math.max(0.0, geo.summitY() - 0.5 - pos.y);
        double outside = Math.sqrt(dx * dx + dz * dz + dy * dy);
        float boundsFade = 1F - GuidingStarEffects.smoothstep(0.5F, 3.5F, (float) outside);
        return archFade * boundsFade;
    }

    static void renderCosmosBackdrop(MultiBufferSource.BufferSource buffers,
                                     Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                     long now, float partial) {
        Minecraft client = Minecraft.getInstance();
        float blend = GuidingStarEffects.localRealmBlend(partial);
        GuidingStarRitual.ClientSession localSession = client.player != null
                ? GuidingStarRitual.clientSessionFor(client.player.getId()) : null;
        if (blend <= 0.01F || localSession == null) return;

        float time = (now % 24000L) + partial;
        Vec3 domeCenter = localSession.geometry.courtyardCenter().add(0, 2.0, 0).subtract(camPos);

        // Write depth once fully opaque so distant terrain/water stays clipped behind the dome.
        RenderType domeType = blend >= 0.99F ? ASTRAL_DOME_OPAQUE : ASTRAL_DOME;
        VertexConsumer dome = buffers.getBuffer(domeType);
        drawAstralCosmosDome(dome, domeCenter, DOME_RADIUS, blend);
        buffers.endBatch(domeType);

        if (blend > 0.02F) {
            VertexConsumer stars = buffers.getBuffer(GuidingStarEffects.STARLIGHT_STARS);
            renderAstralRealmSky(stars, domeCenter, camRight, camUp, blend, time, localSession, now, partial);
            buffers.endBatch(GuidingStarEffects.STARLIGHT_STARS);

            if (localSession.courtyardUnlocked) {
                CoronationEffects.drawSkyConstellations(buffers, localSession, camPos, camRight, camUp,
                        now, partial, GuidingStarEffects.sessionVisibility(localSession, now, partial));
            }
        }
    }

    private static void drawAstralCosmosDome(VertexConsumer consumer, Vec3 center, double radius, float blend) {
        int cZenith = GuidingStarEffects.color(0x010104, blend);
        int cHorizon = GuidingStarEffects.color(0x02040B, blend);
        int cNadir = GuidingStarEffects.color(0x010103, blend);

        for (int lat = 0; lat < DOME_LAT; lat++) {
            double phi0 = -Math.PI * 0.5 + (lat / (double) DOME_LAT) * Math.PI;
            double phi1 = -Math.PI * 0.5 + ((lat + 1) / (double) DOME_LAT) * Math.PI;
            int col0 = domeBandColor(phi0, cZenith, cHorizon, cNadir);
            int col1 = domeBandColor(phi1, cZenith, cHorizon, cNadir);

            double y0 = Math.sin(phi0) * radius;
            double r0 = Math.cos(phi0) * radius;
            double y1 = Math.sin(phi1) * radius;
            double r1 = Math.cos(phi1) * radius;

            for (int lon = 0; lon < DOME_LON; lon++) {
                double th0 = (lon / (double) DOME_LON) * Math.TAU;
                double th1 = ((lon + 1) / (double) DOME_LON) * Math.TAU;
                Vec3 p00 = center.add(Math.cos(th0) * r0, y0, Math.sin(th0) * r0);
                Vec3 p10 = center.add(Math.cos(th1) * r0, y0, Math.sin(th1) * r0);
                Vec3 p11 = center.add(Math.cos(th1) * r1, y1, Math.sin(th1) * r1);
                Vec3 p01 = center.add(Math.cos(th0) * r1, y1, Math.sin(th0) * r1);

                addTri(consumer, p00, p10, p11, col0, col0, col1);
                addTri(consumer, p00, p11, p01, col0, col1, col1);
            }
        }
    }

    private static int domeBandColor(double phi, int zenith, int horizon, int nadir) {
        float norm = (float) (phi / (Math.PI * 0.5));
        if (norm >= 0F) {
            return FastColor.ARGB32.lerp(Mth.clamp(norm * 1.15F, 0F, 1F), horizon, zenith);
        }
        return FastColor.ARGB32.lerp(Mth.clamp(-norm * 1.15F, 0F, 1F), horizon, nadir);
    }

    private static void renderAstralRealmSky(VertexConsumer stars,
                                             Vec3 domeCenter, Vec3 camRight, Vec3 camUp,
                                             float blend, float time, GuidingStarRitual.ClientSession session,
                                             long now, float partial) {
        float pulse = CoronationEffects.skyPulse(session, now, partial);
        double starRadius = 39.5;
        double slowSpin = time * 0.0014;
        double cosS = Math.cos(slowSpin);
        double sinS = Math.sin(slowSpin);

        int particleStride = switch (Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 4;
            case DECREASED -> 2;
            case ALL -> 1;
        };
        int configStride = Math.max(1, (int) Math.round(1.0 / Math.max(0.25, ModConfigAA.starfieldDensity())));
        int stride = Math.max(particleStride, configStride);
        for (int i = 0; i < DOME_STARS.length; i += stride) {
            DomeStar domeStar = DOME_STARS[i];
            double rx = domeStar.dx * cosS - domeStar.dz * sinS;
            double rz = domeStar.dx * sinS + domeStar.dz * cosS;
            Vec3 pos = domeCenter.add(rx * starRadius, domeStar.dy * starRadius, rz * starRadius);
            float twinkle = 0.56F + 0.44F * Mth.sin(time * domeStar.speed + domeStar.phase);
            float starAlpha = blend * Mth.lerp(pulse, twinkle * (domeStar.bright ? 0.98F : 0.78F), 1F);
            double size = domeStar.size * 1.35 * (1 + pulse * 1.15);
            float flare = Math.max(pulse * 0.85F, domeStar.bright ? 0.40F : 0F);
            drawLightweightStar(stars, pos, camRight, camUp, size, domeStar.color, starAlpha, flare);
        }

        ConstellationRenderer.horizontalRing(stars, domeCenter.add(0, -1.8, 0), 25.5, 0.085, 2.6,
                GuidingStarEffects.COLOR_STARLIGHT_BLUE, blend * 0.30F, 64);
        ConstellationRenderer.horizontalRing(stars, domeCenter.add(0, 11.5, 0), 29.5, 0.068, 2.5,
                GuidingStarEffects.COLOR_CHAMPAGNE_GOLD, blend * 0.28F, 64);

        boolean fulfilling = session.phase == GuidingStarRitual.Phase.FULFILLING
                || session.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                || session.phase == GuidingStarRitual.Phase.CORONATION_CEREMONY
                || session.phase == GuidingStarRitual.Phase.COMPLETED;
        float zenithAlpha = blend * (fulfilling ? 0.82F : 0.44F);
        Vec3 zenith = domeCenter.add(0, 22.5, 0);
        int crownRgb = fulfilling
                ? FastColor.ARGB32.lerp(0.65F, GuidingStarEffects.COLOR_MOON_WHITE, session.wishPalette.primaryRgb())
                : GuidingStarEffects.COLOR_STARLIGHT_CYAN;
        int crownInnerRgb = fulfilling ? session.wishPalette.secondaryRgb() : GuidingStarEffects.COLOR_CHAMPAGNE_GOLD;
        int crownCoreRgb = fulfilling ? session.wishPalette.coreRgb() : GuidingStarEffects.COLOR_MOON_WHITE;
        ConstellationRenderer.horizontalRing(stars, zenith, 7.6, 0.052, 2.5, crownRgb, zenithAlpha * 0.68F, 56);
        ConstellationRenderer.horizontalRing(stars, zenith.add(0, 0.2, 0), 4.6, 0.040, 2.4, crownCoreRgb, zenithAlpha * 0.80F, 48);
        ConstellationRenderer.horizontalRing(stars, zenith.add(0, 0.4, 0), 2.1, 0.032, 2.2, crownInnerRgb, zenithAlpha * 0.66F, 40);
        ConstellationRenderer.star(stars, zenith.add(0, 0.5, 0), camRight, camUp,
                fulfilling ? 0.42 : 0.28, crownCoreRgb, zenithAlpha, fulfilling ? 0.85F : 0.45F);
        for (int k = 0; k < 12; k++) {
            double ang = slowSpin * 2.0 + k * (Math.TAU / 12.0);
            double rad = (k % 2 == 0) ? 7.6 : 4.6;
            Vec3 pt = zenith.add(Math.cos(ang) * rad, 0.1, Math.sin(ang) * rad);
            ConstellationRenderer.star(stars, pt, camRight, camUp,
                    (k % 2 == 0) ? 0.18 : 0.12, (k % 2 == 0) ? crownRgb : crownCoreRgb,
                    zenithAlpha * 0.92F, fulfilling ? 0.55F : 0.25F);
        }
    }

    private static void drawLightweightStar(VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up,
                                            double radius, int rgb, float alpha, float flare) {
        if (alpha <= 0.01F || radius <= 1.0E-4) return;
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        int coreAlpha = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        int coreCol = FastColor.ARGB32.color(coreAlpha,
                Math.min(255, red + 60), Math.min(255, green + 60), Math.min(255, blue + 60));
        int edgeCol = FastColor.ARGB32.color(0, red, green, blue);

        float cx = (float) center.x;
        float cy = (float) center.y;
        float cz = (float) center.z;
        float rx = (float) (right.x * radius);
        float ry = (float) (right.y * radius);
        float rz = (float) (right.z * radius);
        float ux = (float) (up.x * radius);
        float uy = (float) (up.y * radius);
        float uz = (float) (up.z * radius);

        consumer.addVertex(cx, cy, cz).setColor(coreCol);
        consumer.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);
        consumer.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);

        consumer.addVertex(cx, cy, cz).setColor(coreCol);
        consumer.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);
        consumer.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);

        consumer.addVertex(cx, cy, cz).setColor(coreCol);
        consumer.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);
        consumer.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);

        consumer.addVertex(cx, cy, cz).setColor(coreCol);
        consumer.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);
        consumer.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);

        if (flare > 0.15F) {
            float spikeLen = (float) (radius * (1.8 + flare * 2.1));
            float spikeHalf = (float) (radius * 0.24);
            int spikeCol = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * flare * 210F), 0, 255), red, green, blue);
            float sx = (float) (right.x * spikeLen);
            float sy = (float) (right.y * spikeLen);
            float sz = (float) (right.z * spikeLen);
            float shx = (float) (up.x * spikeHalf);
            float shy = (float) (up.y * spikeHalf);
            float shz = (float) (up.z * spikeHalf);

            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx + sx, cy + sy, cz + sz).setColor(edgeCol);
            consumer.addVertex(cx + shx, cy + shy, cz + shz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx - shx, cy - shy, cz - shz).setColor(edgeCol);
            consumer.addVertex(cx + sx, cy + sy, cz + sz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx - sx, cy - sy, cz - sz).setColor(edgeCol);
            consumer.addVertex(cx - shx, cy - shy, cz - shz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx + shx, cy + shy, cz + shz).setColor(edgeCol);
            consumer.addVertex(cx - sx, cy - sy, cz - sz).setColor(edgeCol);

            float vx = (float) (up.x * spikeLen);
            float vy = (float) (up.y * spikeLen);
            float vz = (float) (up.z * spikeLen);
            float vhx = (float) (right.x * spikeHalf);
            float vhy = (float) (right.y * spikeHalf);
            float vhz = (float) (right.z * spikeHalf);

            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx + vx, cy + vy, cz + vz).setColor(edgeCol);
            consumer.addVertex(cx + vhx, cy + vhy, cz + vhz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx - vhx, cy - vhy, cz - vhz).setColor(edgeCol);
            consumer.addVertex(cx + vx, cy + vy, cz + vz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx - vx, cy - vy, cz - vz).setColor(edgeCol);
            consumer.addVertex(cx - vhx, cy - vhy, cz - vhz).setColor(edgeCol);
            consumer.addVertex(cx, cy, cz).setColor(spikeCol);
            consumer.addVertex(cx + vhx, cy + vhy, cz + vhz).setColor(edgeCol);
            consumer.addVertex(cx - vx, cy - vy, cz - vz).setColor(edgeCol);
        }
    }

    private static void addTri(VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        consumer.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(ca);
        consumer.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(cb);
        consumer.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(cc);
    }

    private static DomeStar[] buildDomeStars() {
        Random rand = new Random(0x57A25CA7E5L);
        int[] palette = {0xFFFFFF, 0xEDF6FF, 0xCFE6FF, 0xFFF3D6, 0xDDD8FF, 0xD2F4FF};
        DomeStar[] arr = new DomeStar[DOME_STAR_COUNT];
        for (int i = 0; i < DOME_STAR_COUNT; i++) {
            double dx;
            double dy;
            double dz;
            if (i < DOME_STAR_COUNT * 32 / 100) {
                double th = rand.nextDouble() * Math.TAU;
                double band = rand.nextGaussian() * 0.22;
                double tilt = 0.58;
                double lx = Math.cos(th);
                double ly = band;
                double lz = Math.sin(th);
                double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
                lx /= len;
                ly /= len;
                lz /= len;
                dx = lx;
                dy = ly * Math.cos(tilt) - lz * Math.sin(tilt);
                dz = ly * Math.sin(tilt) + lz * Math.cos(tilt);
            } else {
                double u = rand.nextDouble() * 2.0 - 1.0;
                double th = rand.nextDouble() * Math.TAU;
                double rad = Math.sqrt(Math.max(0.0, 1.0 - u * u));
                dx = Math.cos(th) * rad;
                dy = u;
                dz = Math.sin(th) * rad;
            }
            float roll = rand.nextFloat();
            boolean bright = roll < 0.09F;
            double size = bright
                    ? (0.16 + rand.nextDouble() * 0.10)
                    : (roll < 0.30F ? (0.095 + rand.nextDouble() * 0.055) : (0.048 + rand.nextDouble() * 0.045));
            int col = palette[rand.nextInt(palette.length)];
            arr[i] = new DomeStar(dx, dy, dz, size, col,
                    0.04F + rand.nextFloat() * 0.09F, rand.nextFloat() * Mth.TWO_PI, bright);
        }
        return arr;
    }

    private record DomeStar(double dx, double dy, double dz, double size, int color,
                            float speed, float phase, boolean bright) {}
}
