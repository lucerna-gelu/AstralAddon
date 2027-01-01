package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.guidingstar.Coronation;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.Phase;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.sky.constellation.SkyConstellationPosition;
import hellfirepvp.astralsorcery.client.sky.constellation.SkyConstellationPositionLoader;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.client.util.EffectUtil;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarConnection;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.fly.astraladdon.common.guidingstar.Coronation.BEAT;
import static com.fly.astraladdon.common.guidingstar.Coronation.CLIMAX;
import static com.fly.astraladdon.common.guidingstar.Coronation.CONVERGE;
import static com.fly.astraladdon.common.guidingstar.Coronation.COUNT;
import static com.fly.astraladdon.common.guidingstar.Coronation.END;
import static com.fly.astraladdon.common.guidingstar.Coronation.ENTRY_RADIUS;
import static com.fly.astraladdon.common.guidingstar.Coronation.FINALE;
import static com.fly.astraladdon.common.guidingstar.Coronation.OPEN;
import static com.fly.astraladdon.common.guidingstar.Coronation.SUMMON;

class CoronationCeremonyRenderer {

    private static final float YAW_PER_X = -0.35F;
    private static final float PITCH_PER_Y = 0.35F;
    private static final double SKY_RADIUS = 36.5;

    private static final float[][] FALLBACK_SKY_POSITIONS = {
            {90F, 30F}, {140F, 40F}, {60F, 50F}, {100F, 55F},
            {30F, 42F}, {240F, 35F}, {300F, 30F}, {210F, 50F},
            {275F, 45F}, {330F, 45F}, {167F, 60F}, {350F, 62F}
    };

    private static final ResourceLocation TEX_STAR_1 =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/environment/star_1.png");

    private static final RenderType SKY_CONSTELLATION_STAR = RenderType.create(
            AstralAddon.key("coronation_sky_star").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEX_STAR_1)
                    .blend(Blending.ADDITIVE_ALPHA)
                    .disableDepthMask()
                    .disableCull()
                    .particleShaderTarget()
                    .build());

    private static final RenderType SKY_CONSTELLATION_LINE = RenderTypesAA.STAR_LINE_DEPTH;

    private static final RenderType FLOATING_SIGIL_AURA = RenderType.create(
            AstralAddon.key("coronation_floating_sigil_aura").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    private static final RenderType FLOATING_SIGIL_CORE = RenderTypesAA.TRIANGLES_DEPTH;

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(SKY_CONSTELLATION_STAR);
        event.registerRenderBuffer(FLOATING_SIGIL_AURA);
    }

    static void drawAdditiveEffects(VertexConsumer ribbons, VertexConsumer stars, ClientSession session,
                                    Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                    float visibility, float time, long now, float partial) {
        if (session == null || visibility <= 0.01F || !session.courtyardUnlocked) return;
        GuidingStarGeometry geo = session.geometry;
        Vec3 centerWorld = geo.courtyardCenter();
        Vec3 centerRel = centerWorld.subtract(camPos);
        boolean sovereign = CoronationEffects.isSovereign(session);
        float age = CoronationEffects.ceremonyAge(session, now, partial);

        float ceremonyEndFade = 1F;
        if (sovereign && session.phase == Phase.CORONATION_CEREMONY && age > END - 32F) {
            ceremonyEndFade = 1F - CoronationEffects.smooth((age - (END - 32F)) / 32F);
        } else if (sovereign && session.phase != Phase.CORONATION_CEREMONY && session.phase != Phase.CORONATION_WAIT) {
            ceremonyEndFade = 0F;
        }
        if (ceremonyEndFade > 0.01F) {
            for (int i = 0; i < COUNT; i++) {
                float lit = CoronationEffects.pillarLitProgress(session, i, now, partial);
                if (lit <= 0.01F) continue;

                float impactFlare = 0F;
                if (sovereign && age >= OPEN && age < FINALE) {
                    float localT = age - (OPEN + i * BEAT);
                    if (localT >= SUMMON) {
                        impactFlare = 1F - CoronationEffects.smooth((localT - SUMMON) / 22F);
                    }
                } else if (sovereign && age >= FINALE && age < CLIMAX) {
                    float finaleTick = age - FINALE;
                    float waveDist = Math.abs(finaleTick - i * 4F);
                    if (waveDist < 14F) {
                        impactFlare = (1F - waveDist / 14F) * 0.55F;
                    }
                    impactFlare += CoronationEffects.smooth((finaleTick - 44F) / 76F) * 0.35F;
                } else if (sovereign && age >= CLIMAX) {
                    impactFlare = (1F - CoronationEffects.smooth((age - CLIMAX) / 48F)) * 0.85F;
                }

                int colRgb = CoronationEffects.ORDER[i].constellation().getConstellationColor().getColor() & 0xFFFFFF;
                int brightRgb = CoronationEffects.ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                Vec3 axisRel = geo.pillarBase(i).subtract(camPos);
                float baseStrength = sovereign ? 1.0F : 0.44F;
                float sheathAlpha = visibility * lit * ceremonyEndFade * baseStrength;

                drawEnvelopingPillarSheath(ribbons, axisRel,
                        CoronationEffects.BEAM_BOTTOM_OFFSET, CoronationEffects.BEAM_TOP_OFFSET,
                        0.90 + impactFlare * 0.14, 1.34 + impactFlare * 0.24,
                        colRgb, brightRgb, sheathAlpha, impactFlare, time + i * 1.35F);
            }
        }

        if (!sovereign && (session.phase == Phase.IN_COURTYARD || session.phase == Phase.FULFILLING || session.phase == Phase.COMPLETED)) {
            drawCourtyardOrbitBladeTrails(ribbons, session, centerWorld, camPos, time, 0.165, visibility * 0.82F, false, partial);
        }

        if (!sovereign) return;

        if (session.phase == Phase.CORONATION_WAIT || (session.phase == Phase.FULFILLING
                && (now - session.clientPhaseTick) >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK)) {
            float pulse = (time * 0.028F) % 1.0F;
            float ringAlpha = visibility * (1F - pulse) * (1F - pulse) * 0.68F;
            double rad = 0.55 + (1F - (1F - pulse) * (1F - pulse)) * (ENTRY_RADIUS + 0.95);
            ConstellationRenderer.horizontalRing(stars, centerRel.add(0, 0.08, 0), rad, 0.028, 2.5, 0x80DAFF, ringAlpha, 48);
            ConstellationRenderer.horizontalRing(stars, centerRel.add(0, 0.06, 0), ENTRY_RADIUS, 0.022, 2.4, 0xE8F8FF,
                    visibility * (0.44F + 0.16F * Mth.sin(time * 0.10F)), 48);
        }

        if (age < 0F) return;

        if (age >= OPEN && age < FINALE) {
            for (int i = 0; i < COUNT; i++) {
                float localT = age - (OPEN + i * BEAT);
                if (localT >= SUMMON && localT < SUMMON + 18F) {
                    float u = (localT - SUMMON) / 18F;
                    float expand = 1F - (1F - u) * (1F - u);
                    float fade = (1F - u) * (1F - u) * visibility;
                    int rgb = CoronationEffects.ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    Vec3 crownRel = geo.pillarBase(i).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0).subtract(camPos);
                    Vec3 footRel = geo.pillarBase(i).add(0, 0.12, 0).subtract(camPos);
                    StarlightDrawUtil.drawWaveRing(ribbons, crownRel, 0.55 + expand * 2.8,
                            0.65, 0.26, 0.18, rgb, fade * 0.84F);
                    StarlightDrawUtil.drawWaveRing(ribbons, footRel, 0.65 + expand * 3.4,
                            0.74, 0.30, 0.16, rgb, fade * 0.66F);
                }
            }
        }

        if (session.phase == Phase.CORONATION_CEREMONY && age >= FINALE && age < END - 8F) {
            float trailFade = CoronationEffects.smooth((age - FINALE) / 18F)
                    * (1F - CoronationEffects.smooth((age - (END - 28F)) / 22F));
            drawCourtyardOrbitBladeTrails(ribbons, session, centerWorld, camPos, age,
                    Coronation.bladeAngularSpeed(age), visibility * trailFade, true, partial);
        }

        if (age >= FINALE && age < CLIMAX) {
            float finaleTick = age - FINALE;
            for (int i = 0; i < COUNT; i++) {
                float pulseTick = finaleTick - i * 4F;
                if (pulseTick >= 0F && pulseTick < 22F) {
                    float u = pulseTick / 22F;
                    float expand = 1F - (1F - u) * (1F - u);
                    float fade = (1F - u) * (1F - u) * visibility;
                    int rgb = CoronationEffects.ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    Vec3 crownRel = geo.pillarBase(i).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0).subtract(camPos);
                    StarlightDrawUtil.drawWaveRing(ribbons, crownRel, 0.65 + expand * 3.0,
                            0.55, 0.22, 0.14, rgb, fade * 0.72F);
                }
            }
            if (finaleTick >= 44F) {
                float convergeU = CoronationEffects.smooth((finaleTick - 44F) / (CONVERGE - 44F));
                float pulse = (finaleTick * 0.045F) % 1.0F;
                double rad = Mth.lerp(1F - pulse, 1.4, 11.2);
                ConstellationRenderer.horizontalRing(stars, centerRel.add(0, 0.12, 0), rad, 0.036, 2.6, 0x88D4FF,
                        visibility * convergeU * pulse * (1F - pulse) * 2.2F, 56);
            }
        }

        if (age >= CLIMAX) {
            float ft = age - CLIMAX;
            float waveU = Mth.clamp(ft / 56F, 0F, 1F);
            if (waveU < 1F) {
                float expand = 1F - (1F - waveU) * (1F - waveU);
                float fade = (1F - waveU) * (1F - waveU) * visibility;
                StarlightDrawUtil.drawWaveRing(ribbons, centerRel.add(0, 0.16, 0),
                        Mth.lerp(expand, 0.6, 16.5), 2.3, 0.72, 0.45, 0x68B8FF, fade * 0.90F);
                StarlightDrawUtil.drawWaveRing(ribbons, centerRel.add(0, 0.24, 0),
                        Mth.lerp(expand, 0.35, 11.8), 1.45, 0.48, 0.32, 0xFFF4D4, fade * 0.94F);
            }
            if (ft >= 28F && ft < 84F) {
                float echoU = (ft - 28F) / 56F;
                float expand = 1F - (1F - echoU) * (1F - echoU);
                float fade = (1F - echoU) * (1F - echoU) * visibility;
                StarlightDrawUtil.drawWaveRing(ribbons, centerRel.add(0, 0.20, 0),
                        Mth.lerp(expand, 0.8, 14.5), 1.6, 0.52, 0.30, 0xF6E09C, fade * 0.68F);
            }

            float crownVis = visibility * CoronationEffects.smooth(ft / 18F);
            if (session.phase == Phase.CORONATION_CEREMONY && age > END - 32F) {
                crownVis *= 1F - CoronationEffects.smooth((age - (END - 32F)) / 32F);
            } else if (session.phase != Phase.CORONATION_CEREMONY) {
                crownVis = 0F;
            }
            if (crownVis > 0.02F) {
                double lift = Coronation.playerLift(Math.min(age, END));
                Vec3 crownCenter = centerRel.add(0, lift + 2.42, 0);
                double radius = Mth.lerp(CoronationEffects.smooth(ft / 24F), 0.45, 1.58);
                double spin = ft * 0.026;
                ConstellationRenderer.horizontalRing(stars, crownCenter, radius, 0.015, 2.4, 0xCBEAFF, crownVis * 0.72F, 48);
                ConstellationRenderer.horizontalRing(stars, crownCenter.add(0, 0.05, 0), radius * 0.82, 0.010, 2.1, 0xF6E09C, crownVis * 0.58F, 44);

                Vec3 prevStar = null;
                Vec3 firstStar = null;
                for (int i = 0; i < COUNT; i++) {
                    double ang = spin + i * (Math.TAU / COUNT);
                    Vec3 pt = crownCenter.add(Math.cos(ang) * radius, 0.06 * Math.sin(ang * 3 + ft * 0.08), Math.sin(ang) * radius);
                    int rgb = CoronationEffects.ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    ConstellationRenderer.star(stars, pt, camRight, camUp, 0.13, rgb, crownVis * 0.96F, 0.82F);
                    if (prevStar != null) {
                        ConstellationRenderer.connection(stars, prevStar, pt, 0.17, 0xDCEFFF, 1F, crownVis * 0.46F, 0.26F);
                    } else {
                        firstStar = pt;
                    }
                    prevStar = pt;
                }
                if (prevStar != null && firstStar != null) {
                    ConstellationRenderer.connection(stars, prevStar, firstStar, 0.17, 0xDCEFFF, 1F, crownVis * 0.46F, 0.26F);
                }
            }
        }
    }

    static void drawSkyConstellations(MultiBufferSource.BufferSource buffers, ClientSession session,
                                      Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                      long now, float partial, float opacity) {
        if (opacity <= 0.01F || !session.courtyardUnlocked) return;
        float blend = GuidingStarEffects.localRealmBlend(partial);
        if (blend <= 0.02F) return;

        GuidingStarGeometry geo = session.geometry;
        float age = CoronationEffects.ceremonyAge(session, now, partial);
        boolean sovereign = CoronationEffects.isSovereign(session);

        VertexConsumer lineConsumer = buffers.getBuffer(SKY_CONSTELLATION_LINE);
        VertexConsumer starConsumer = buffers.getBuffer(SKY_CONSTELLATION_STAR);
        boolean drewAny = false;

        SkySlot[] slots = matchSkySlotsToPillars(geo);
        Vec3 domeCenterWorld = geo.courtyardCenter().add(0, 2.0, 0);

        for (int i = 0; i < COUNT; i++) {
            BaseConstellation cst = CoronationEffects.ORDER[i].constellation();
            SkySlot slot = slots[i];

            float localT = (sovereign && age >= 0F) ? (age - (OPEN + i * BEAT)) : -100F;
            boolean draining = sovereign && age >= 0F && age < FINALE && localT >= 0F && localT < SUMMON;
            boolean alreadyDrained = sovereign && age >= 0F && (age >= FINALE || localT >= SUMMON);
            float skyReturn = (sovereign && age >= CLIMAX) ? CoronationEffects.smooth((age - CLIMAX) / 36F) : 0F;

            float visFactor;
            float drainFlash = 0F;
            if (alreadyDrained) {
                visFactor = skyReturn;
            } else if (draining) {
                float u = Mth.clamp(localT / (float) SUMMON, 0F, 1F);
                visFactor = 1F - CoronationEffects.smooth(u);
                drainFlash = Mth.sin(Mth.clamp(localT / 5F, 0F, 1F) * Mth.PI) * 0.45F;
            } else {
                visFactor = 1F;
            }

            float alphaMul = opacity * blend * visFactor;
            if (alphaMul <= 0.01F) continue;
            drewAny = true;

            Map<StarLocation, Vec3> starPositions = new HashMap<>(cst.getStars().size() * 2);
            for (StarLocation starLoc : cst.getStars()) {
                Vec3 skyWorld = skyStarWorld(domeCenterWorld, slot.yaw(), slot.pitch(), starLoc);
                starPositions.put(starLoc, skyWorld.subtract(camPos));
            }

            double starHalf = 0.365 * (1.0 + drainFlash * 0.35);
            double lineHalf = 0.165 * (1.0 + drainFlash * 0.25);
            ColorWrapper cstColor = cst.getConstellationColor();
            ColorWrapper drawColor = drainFlash > 0.05F || skyReturn > 0.05F ? cstColor.brighter() : cstColor;

            for (StarConnection conn : cst.getStarConnections()) {
                Vec3 a = starPositions.get(conn.getLeft());
                Vec3 b = starPositions.get(conn.getRight());
                if (a == null || b == null) continue;
                RandomSource connRand = RandomSource.create(conn.getLeft().hashCode() * 31L ^ conn.getRight().hashCode() * 31L);
                float flicker = EffectUtil.flicker(0.02F + connRand.nextFloat() * 0.04F, partial);
                float brightness = Mth.clamp((flicker * 0.5F + 0.45F) * (1F + drainFlash * 0.5F) * alphaMul, 0F, 1F);
                int argb = drawColor.copyWithAlpha(Math.round(brightness * 255F)).getColor();
                drawTexturedLineQuad(lineConsumer, a, b, camRight, lineHalf, argb);
            }

            for (Map.Entry<StarLocation, Vec3> entry : starPositions.entrySet()) {
                StarLocation starLoc = entry.getKey();
                Vec3 pt = entry.getValue();
                RandomSource starRand = RandomSource.create(starLoc.hashCode() * 31L);
                float flicker = EffectUtil.flicker(0.02F + starRand.nextFloat() * 0.04F, partial);
                float brightness = Mth.clamp((flicker * 0.5F + 0.48F) * (1F + drainFlash * 0.55F) * alphaMul, 0F, 1F);
                int argb = drawColor.copyWithAlpha(Math.round(brightness * 255F)).getColor();
                drawBillboardTexQuad(starConsumer, pt, camRight, camUp, starHalf, argb);
            }
        }

        if (drewAny) {
            buffers.endBatch(SKY_CONSTELLATION_LINE);
            buffers.endBatch(SKY_CONSTELLATION_STAR);
        }
    }

    static void drawDescendingAndImprints(MultiBufferSource.BufferSource buffers, ClientSession session,
                                          Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                          long now, float partial, float opacity) {
        if (opacity <= 0.01F || !session.courtyardUnlocked) return;
        GuidingStarGeometry geo = session.geometry;
        float age = CoronationEffects.ceremonyAge(session, now, partial);
        boolean sovereign = CoronationEffects.isSovereign(session);
        float animT = (now % 24000L) + partial;

        VertexConsumer auraConsumer = null;
        VertexConsumer coreConsumer = null;
        double topBlockCenterY = geo.summitY() + GuidingStarGeometry.PILLAR_HEIGHT - 0.5;

        for (int i = 0; i < COUNT; i++) {
            float lit = CoronationEffects.pillarLitProgress(session, i, now, partial);
            if (lit <= 0.01F) continue;
            if (auraConsumer == null) {
                auraConsumer = buffers.getBuffer(FLOATING_SIGIL_AURA);
                coreConsumer = buffers.getBuffer(FLOATING_SIGIL_CORE);
            }

            BaseConstellation cst = CoronationEffects.ORDER[i].constellation();
            Vec3 pillarBase = geo.pillarBase(i);

            float impactGlow = 0F;
            if (sovereign && age >= OPEN && age < FINALE) {
                float localT = age - (OPEN + i * BEAT);
                if (localT >= SUMMON) {
                    impactGlow = 1F - CoronationEffects.smooth((localT - SUMMON) / 16F);
                }
            }

            double standOff = 0.5 + 0.16 + 0.016 * Mth.sin(animT * 0.065F + i * 0.85F) + impactGlow * 0.10;
            double vertBob = 0.024 * Mth.sin(animT * 0.052F + i * 1.15F);
            Vec3 blockCenter = new Vec3(pillarBase.x, topBlockCenterY + vertBob, pillarBase.z).subtract(camPos);

            float breathe = 0.90F + 0.10F * Mth.sin(animT * 0.08F + i * 0.9F);
            int rawRgb = cst.getConstellationColor().getColor() & 0xFFFFFF;
            int brightRgb = cst.getConstellationColor().brighter().getColor() & 0xFFFFFF;
            int contrastRgb = deepenForWhiteMarble(rawRgb);
            float sigilAlpha = Mth.clamp(opacity * lit * (0.88F * breathe + 0.12F * impactGlow), 0F, 1F);
            float flare = 0.42F + impactGlow * 0.52F;

            for (int face = 0; face < 4; face++) {
                Vec3 normal;
                Vec3 right;
                switch (face) {
                    case 0 -> {
                        normal = new Vec3(0, 0, 1);
                        right = new Vec3(1, 0, 0);
                    }
                    case 1 -> {
                        normal = new Vec3(1, 0, 0);
                        right = new Vec3(0, 0, -1);
                    }
                    case 2 -> {
                        normal = new Vec3(0, 0, -1);
                        right = new Vec3(-1, 0, 0);
                    }
                    default -> {
                        normal = new Vec3(-1, 0, 0);
                        right = new Vec3(0, 0, 1);
                    }
                }
                Vec3 up = new Vec3(0, 1, 0);
                Vec3 hoverCenter = blockCenter.add(normal.scale(standOff));
                drawFloatingConstellationSigil(auraConsumer, coreConsumer, hoverCenter, normal, right, up,
                        cst, contrastRgb, brightRgb, sigilAlpha, flare);
            }
        }

        if (auraConsumer != null) {
            buffers.endBatch(FLOATING_SIGIL_AURA);
            buffers.endBatch(FLOATING_SIGIL_CORE);
        }
    }

    static SkySlot[] matchSkySlotsToPillars(GuidingStarGeometry geo) {
        List<SkySlot> raw = new ArrayList<>(COUNT);
        List<SkyConstellationPosition> loaded = SkyConstellationPositionLoader.getInstance().getPositions();
        if (loaded.size() >= COUNT) {
            for (int i = 0; i < COUNT; i++) {
                SkyConstellationPosition pos = loaded.get(i);
                Vec3 dir = skyUnitDir(pos.yaw(), pos.pitch());
                raw.add(new SkySlot(pos.yaw(), pos.pitch(), Math.atan2(dir.z, dir.x)));
            }
        } else {
            for (int i = 0; i < COUNT; i++) {
                float yaw = FALLBACK_SKY_POSITIONS[i][0];
                float pitch = FALLBACK_SKY_POSITIONS[i][1];
                Vec3 dir = skyUnitDir(yaw, pitch);
                raw.add(new SkySlot(yaw, pitch, Math.atan2(dir.z, dir.x)));
            }
        }

        Vec3 center = geo.courtyardCenter();
        Vec3 pillar0 = geo.pillarBase(0).subtract(center);
        double refAz = Math.atan2(pillar0.z, pillar0.x);
        raw.sort(Comparator.comparingDouble(slot -> wrapPositiveAngle(slot.azimuth() - refAz)));

        SkySlot[] result = new SkySlot[COUNT];
        for (int i = 0; i < COUNT; i++) {
            result[i] = raw.get(i);
        }
        return result;
    }

    static Vec3 skyStarWorld(Vec3 domeCenterWorld, float centerYaw, float centerPitch, StarLocation star) {
        int ox = star.x() - 16;
        int oy = star.y() - 16;
        float starPitch = centerPitch + oy * PITCH_PER_Y;
        float starYaw = centerYaw + adjustYaw(ox * YAW_PER_X, starPitch);
        return domeCenterWorld.add(skyUnitDir(starYaw, starPitch).scale(SKY_RADIUS));
    }

    private static void drawEnvelopingPillarSheath(VertexConsumer consumer, Vec3 axisRel,
                                                   double yMin, double yMax,
                                                   double innerRadius, double outerRadius,
                                                   int outerRgb, int innerRgb,
                                                   float alpha, float impactFlare, float time) {
        if (alpha <= 0.01F) return;
        double distXZ = Math.hypot(axisRel.x, axisRel.z);
        double vx = distXZ > 1.0E-4 ? -axisRel.x / distXZ : 0.0;
        double vz = distXZ > 1.0E-4 ? -axisRel.z / distXZ : 1.0;

        float innerA = Mth.clamp(alpha * (0.28F + impactFlare * 0.24F), 0F, 0.62F);
        float outerA = Mth.clamp(alpha * (0.19F + impactFlare * 0.18F), 0F, 0.46F);

        drawFeatheredLightCylinder(consumer, axisRel, yMin, yMax, innerRadius, vx, vz, innerRgb, innerA, time * 1.1F);
        drawFeatheredLightCylinder(consumer, axisRel, yMin, yMax, outerRadius, vx, vz, outerRgb, outerA, -time * 0.7F);
    }

    private static void drawFeatheredLightCylinder(VertexConsumer consumer, Vec3 axisRel,
                                                   double yMin, double yMax, double radius,
                                                   double vx, double vz, int rgb, float baseAlpha, float phase) {
        if (baseAlpha <= 0.006F) return;
        int segs = 16;
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        float y0 = (float) (axisRel.y + yMin);
        float y1 = (float) (axisRel.y + yMax);

        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);

            double f0 = Math.pow(Math.abs(c0 * vx + s0 * vz), 1.45);
            double f1 = Math.pow(Math.abs(c1 * vx + s1 * vz), 1.45);
            double shimmer0 = 0.88 + 0.12 * Math.sin(phase * 0.08 + a0 * 2.0);
            double shimmer1 = 0.88 + 0.12 * Math.sin(phase * 0.08 + a1 * 2.0);

            int alpha0 = Mth.clamp(Math.round(baseAlpha * (float) (f0 * shimmer0) * 255F), 0, 255);
            int alpha1 = Mth.clamp(Math.round(baseAlpha * (float) (f1 * shimmer1) * 255F), 0, 255);
            if (alpha0 <= 1 && alpha1 <= 1) continue;

            int col0 = FastColor.ARGB32.color(alpha0, red, green, blue);
            int col1 = FastColor.ARGB32.color(alpha1, red, green, blue);

            float x0 = (float) (axisRel.x + c0 * radius);
            float z0 = (float) (axisRel.z + s0 * radius);
            float x1 = (float) (axisRel.x + c1 * radius);
            float z1 = (float) (axisRel.z + s1 * radius);

            consumer.addVertex(x0, y0, z0).setColor(col0);
            consumer.addVertex(x1, y0, z1).setColor(col1);
            consumer.addVertex(x1, y1, z1).setColor(col1);
            consumer.addVertex(x0, y1, z0).setColor(col0);
        }
    }

    private static void drawCourtyardOrbitBladeTrails(VertexConsumer ribbons, ClientSession session,
                                                      Vec3 centerWorld, Vec3 camPos, float animTime,
                                                      double omega, float alpha, boolean rainbow, float partial) {
        if (alpha <= 0.01F) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        AABB box = new AABB(centerWorld, centerWorld).inflate(12.5);
        List<AstralBladeEntity> blades = level.getEntitiesOfClass(AstralBladeEntity.class, box,
                blade -> blade.isAlive() && !blade.isEcho() && blade.visualOwner() == session.ownerId
                        && !blade.isRecalled() && !blade.isVoidHidden());
        for (AstralBladeEntity blade : blades) {
            Vec3 pos = blade.getPosition(partial);
            if (Math.hypot(pos.x - centerWorld.x, pos.z - centerWorld.z) < 4.8) continue;
            drawFastBladeOrbitTrail(ribbons, centerWorld, pos, camPos, animTime, omega, alpha, blade.isDarkTwin(), rainbow);
        }
    }

    private static void drawFastBladeOrbitTrail(VertexConsumer ribbons, Vec3 centerWorld, Vec3 renderedBladeWorld,
                                                Vec3 camPos, float animTime, double omega, float alpha,
                                                boolean darkTwin, boolean rainbow) {
        if (alpha <= 0.01F) return;
        double dx = renderedBladeWorld.x - centerWorld.x;
        double dz = renderedBladeWorld.z - centerWorld.z;
        double headRadius = Math.hypot(dx, dz);
        if (headRadius < 0.8) return;

        double headAngle = Math.atan2(dz, dx);
        double headY = renderedBladeWorld.y;
        double hiltAngle = headAngle - 0.42 / headRadius;
        double arcSpan = Math.min(Math.PI * 1.15, omega * 9.5);
        if (arcSpan < 0.08) return;

        int steps = 48;
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 prevPt = null;
        Vec3 prevRad = null;
        float prevT = 0F;

        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps;
            double ang = hiltAngle - u * arcSpan;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            Vec3 worldPt = new Vec3(centerWorld.x + cos * headRadius, headY, centerWorld.z + sin * headRadius);
            Vec3 relPt = worldPt.subtract(camPos);
            Vec3 radDir = new Vec3(cos, 0, sin);

            if (prevPt != null) {
                float head0 = 1F - prevT;
                float head1 = 1F - u;
                float a0 = alpha * head0 * head0;
                float a1 = alpha * head1 * head1;

                int outerRgb;
                int coreRgb;
                if (darkTwin) {
                    outerRgb = 0x5B35D8;
                    coreRgb = 0xC8B4FF;
                } else if (rainbow) {
                    int cstIdx = ((int) Math.floor((animTime * 0.22 + u * 4.0) % COUNT) + COUNT) % COUNT;
                    int cstRgb = CoronationEffects.ORDER[cstIdx].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    outerRgb = FastColor.ARGB32.lerp(0.55F, 0x62B8FF, cstRgb) & 0xFFFFFF;
                    coreRgb = 0xFFF8E8;
                } else {
                    outerRgb = 0x9AD2FF;
                    coreRgb = 0xFFF6DE;
                }

                double outerW0 = Mth.lerp(prevT, 0.30, 0.02);
                double outerW1 = Mth.lerp(u, 0.30, 0.02);
                double coreW0 = Mth.lerp(prevT, 0.10, 0.01);
                double coreW1 = Mth.lerp(u, 0.10, 0.01);

                StarRainTrail.strip(ribbons, prevPt, relPt, prevRad.scale(outerW0), radDir.scale(outerW1),
                        outerRgb, a0 * 0.72F, a1 * 0.72F);
                StarRainTrail.strip(ribbons, prevPt, relPt, prevRad.scale(coreW0), radDir.scale(coreW1),
                        coreRgb, a0 * 0.92F, a1 * 0.92F);
                StarRainTrail.strip(ribbons, prevPt, relPt, up.scale(outerW0 * 0.72), up.scale(outerW1 * 0.72),
                        outerRgb, a0 * 0.56F, a1 * 0.56F);
                StarRainTrail.strip(ribbons, prevPt, relPt, up.scale(coreW0 * 0.78), up.scale(coreW1 * 0.78),
                        darkTwin ? 0xE2D6FF : 0xFFFFFF, a0 * 0.82F, a1 * 0.82F);
            }
            prevPt = relPt;
            prevRad = radDir;
            prevT = u;
        }
    }

    private static int deepenForWhiteMarble(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        int max = Math.max(red, Math.max(green, blue));
        int min = Math.min(red, Math.min(green, blue));
        // Shift near-white constellations toward deep indigo so lines remain legible over white marble.
        if (max - min < 32 && max > 170) {
            return 0x2B59A8;
        }
        int dr = Mth.clamp(Math.round(red * 0.62F), 16, 210);
        int dg = Mth.clamp(Math.round(green * 0.62F), 16, 210);
        int db = Mth.clamp(Math.round(blue * 0.68F), 24, 225);
        return (dr << 16) | (dg << 8) | db;
    }

    private static void drawFloatingConstellationSigil(VertexConsumer auraConsumer, VertexConsumer coreConsumer,
                                                       Vec3 center, Vec3 faceNormal, Vec3 right, Vec3 up,
                                                       BaseConstellation cst, int contrastRgb, int brightRgb,
                                                       float alpha, float flare) {
        float minX = 32F;
        float maxX = 0F;
        float minY = 32F;
        float maxY = 0F;
        for (StarLocation starLoc : cst.getStars()) {
            if (starLoc.x() < minX) {
                minX = starLoc.x();
            }
            if (starLoc.x() > maxX) {
                maxX = starLoc.x();
            }
            if (starLoc.y() < minY) {
                minY = starLoc.y();
            }
            if (starLoc.y() > maxY) {
                maxY = starLoc.y();
            }
        }
        float midX = (minX + maxX) * 0.5F;
        float midY = (minY + maxY) * 0.5F;
        float span = Math.max(12F, Math.max(maxX - minX, maxY - minY));
        double scale = 0.62 / span;

        Vec3 coreOffset = faceNormal.scale(0.005);
        Map<StarLocation, Vec3> auraPts = new HashMap<>(cst.getStars().size() * 2);
        Map<StarLocation, Vec3> corePts = new HashMap<>(cst.getStars().size() * 2);
        for (StarLocation starLoc : cst.getStars()) {
            Vec3 pt = center
                    .add(right.scale((starLoc.x() - midX) * scale))
                    .add(up.scale((midY - starLoc.y()) * scale));
            auraPts.put(starLoc, pt);
            corePts.put(starLoc, pt.add(coreOffset));
        }

        for (StarConnection conn : cst.getStarConnections()) {
            Vec3 a = auraPts.get(conn.getLeft());
            Vec3 b = auraPts.get(conn.getRight());
            if (a == null || b == null) continue;
            drawFlatInlayLine(auraConsumer, a, b, faceNormal, 0.017, contrastRgb, alpha * 0.72F);
        }
        for (Vec3 pt : auraPts.values()) {
            drawFlatStarDiamond(auraConsumer, pt, right, up, 0.044, contrastRgb, alpha * 0.82F);
        }

        for (StarConnection conn : cst.getStarConnections()) {
            Vec3 a = corePts.get(conn.getLeft());
            Vec3 b = corePts.get(conn.getRight());
            if (a == null || b == null) continue;
            drawFlatInlayLine(coreConsumer, a, b, faceNormal, 0.011, brightRgb, alpha * 0.84F);
            drawFlatInlayLine(coreConsumer, a, b, faceNormal, 0.0045, 0xFFFFFF, alpha * 0.90F);
        }
        for (Vec3 pt : corePts.values()) {
            ConstellationRenderer.star(coreConsumer, pt, right, up, 0.036, brightRgb, alpha, flare);
        }
    }

    private static void drawFlatStarDiamond(VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up,
                                            double radius, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double waist = radius * 0.28;
        int cCenter = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        int cTip = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 0.20F * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);

        Vec3 top = center.add(up.scale(radius));
        Vec3 bot = center.subtract(up.scale(radius));
        Vec3 rgt = center.add(right.scale(radius));
        Vec3 lft = center.subtract(right.scale(radius));
        Vec3 ne = center.add(right.scale(waist)).add(up.scale(waist));
        Vec3 nw = center.subtract(right.scale(waist)).add(up.scale(waist));
        Vec3 sw = center.subtract(right.scale(waist)).subtract(up.scale(waist));
        Vec3 se = center.add(right.scale(waist)).subtract(up.scale(waist));

        Vec3[] ring = {top, ne, rgt, se, bot, sw, lft, nw};
        for (int i = 0; i < 8; i++) {
            Vec3 p0 = ring[i];
            Vec3 p1 = ring[(i + 1) & 7];
            int col0 = (i & 1) == 0 ? cTip : cCenter;
            int col1 = ((i + 1) & 1) == 0 ? cTip : cCenter;
            consumer.addVertex((float) center.x, (float) center.y, (float) center.z).setColor(cCenter);
            consumer.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setColor(col0);
            consumer.addVertex((float) p1.x, (float) p1.y, (float) p1.z).setColor(col1);
        }
    }

    private static void drawFlatInlayLine(VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 faceNormal,
                                          double halfWidth, int rgb, float alpha) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-7) return;
        Vec3 side = dir.cross(faceNormal);
        if (side.lengthSqr() < 1.0E-7) return;
        side = side.normalize().scale(halfWidth);
        int argb = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        Vec3 v0 = a.subtract(side);
        Vec3 v1 = a.add(side);
        Vec3 v2 = b.add(side);
        Vec3 v3 = b.subtract(side);
        consumer.addVertex((float) v0.x, (float) v0.y, (float) v0.z).setColor(argb);
        consumer.addVertex((float) v1.x, (float) v1.y, (float) v1.z).setColor(argb);
        consumer.addVertex((float) v2.x, (float) v2.y, (float) v2.z).setColor(argb);
        consumer.addVertex((float) v0.x, (float) v0.y, (float) v0.z).setColor(argb);
        consumer.addVertex((float) v2.x, (float) v2.y, (float) v2.z).setColor(argb);
        consumer.addVertex((float) v3.x, (float) v3.y, (float) v3.z).setColor(argb);
    }

    private static float adjustYaw(float yaw, float atPitch) {
        float scaleFactor = (float) Math.pow(Math.max(1F - atPitch / 80F, 0F), 3.0);
        return yaw + (yaw * (scaleFactor * 4.5F));
    }

    private static Vec3 skyUnitDir(float yawDeg, float pitchDeg) {
        double yRad = Math.toRadians(yawDeg);
        double pRad = Math.toRadians(pitchDeg);
        double sinP = Math.sin(pRad);
        return new Vec3(-sinP * Math.cos(yRad), Math.cos(pRad), sinP * Math.sin(yRad));
    }

    private static double wrapPositiveAngle(double angle) {
        double mod = angle % Math.TAU;
        return mod < 0 ? mod + Math.TAU : mod;
    }

    private static void drawBillboardTexQuad(VertexConsumer consumer, Vec3 center, Vec3 right, Vec3 up, double half, int argb) {
        Vec3 scaledRight = right.scale(half);
        Vec3 scaledUp = up.scale(half);
        Vec3 a = center.subtract(scaledRight).subtract(scaledUp);
        Vec3 b = center.add(scaledRight).subtract(scaledUp);
        Vec3 c = center.add(scaledRight).add(scaledUp);
        Vec3 d = center.subtract(scaledRight).add(scaledUp);
        consumer.addVertex((float) a.x, (float) a.y, (float) a.z).setUv(0F, 1F).setColor(argb);
        consumer.addVertex((float) b.x, (float) b.y, (float) b.z).setUv(1F, 1F).setColor(argb);
        consumer.addVertex((float) c.x, (float) c.y, (float) c.z).setUv(1F, 0F).setColor(argb);
        consumer.addVertex((float) d.x, (float) d.y, (float) d.z).setUv(0F, 0F).setColor(argb);
    }

    private static void drawTexturedLineQuad(VertexConsumer consumer, Vec3 from, Vec3 to, Vec3 fallbackRight, double halfW, int argb) {
        Vec3 span = to.subtract(from);
        if (span.lengthSqr() < 1.0E-6) return;
        Vec3 mid = from.add(to).scale(0.5);
        Vec3 perp = span.cross(mid);
        if (perp.lengthSqr() < 1.0E-6) {
            perp = fallbackRight;
        }
        perp = perp.normalize().scale(halfW);

        Vec3 a = from.subtract(perp);
        Vec3 b = to.subtract(perp);
        Vec3 c = to.add(perp);
        Vec3 d = from.add(perp);
        consumer.addVertex((float) a.x, (float) a.y, (float) a.z).setUv(0F, 0F).setColor(argb);
        consumer.addVertex((float) b.x, (float) b.y, (float) b.z).setUv(1F, 0F).setColor(argb);
        consumer.addVertex((float) c.x, (float) c.y, (float) c.z).setUv(1F, 1F).setColor(argb);
        consumer.addVertex((float) d.x, (float) d.y, (float) d.z).setUv(0F, 1F).setColor(argb);
    }

    record SkySlot(float yaw, float pitch, double azimuth) {}
}
