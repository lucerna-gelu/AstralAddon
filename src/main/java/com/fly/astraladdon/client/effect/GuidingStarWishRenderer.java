package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.NodeKind;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.PathNode;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXPersistenceFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import java.util.ArrayList;
import java.util.List;

class GuidingStarWishRenderer {

    private static final ResourceLocation TEX_LIQUID_STARLIGHT =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/block/liquid_starlight_still.png");

    private static final int STARLIGHT_FRAMES = 64;
    private static final int RING_SIDES = 36;

    private static final RenderType LIQUID_STARLIGHT = RenderType.create(
            AstralAddon.key("guiding_liquid_starlight").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEX_LIQUID_STARLIGHT)
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .particleShaderTarget()
                    .build());

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LIQUID_STARLIGHT);
    }

    static void tickFulfillingWish(ClientLevel level, GuidingStarRitual.ClientSession session,
                                   long now, RandomSource rand) {
        GuidingStarGeometry geo = session.geometry;
        long fulfillAge = Math.max(0L, now - session.clientPhaseTick);
        Vec3 poolCenter = geo.courtyardCenter();
        WishEffectPalette palette = session.wishPalette;
        ColorWrapper primaryFx = palette.primaryColor();
        ColorWrapper secondaryFx = palette.secondaryColor();
        ColorWrapper coreFx = palette.coreColor();

        if (session.wishVfxStage < 1 && fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 16) {
            session.wishVfxStage = 1;
            Vec3 focus = poolCenter.add(0, 2.35, 0);
            for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
                Vec3 crown = geo.pillarBase(k).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);
                spawnAstralBeam(new Vector3(crown), new Vector3(focus), primaryFx, 0.16, 0.78F, 22);
            }
            spawnAstralBeam(new Vector3(poolCenter.add(0, 32.0, 0)),
                    new Vector3(poolCenter.add(0, 0.20, 0)), secondaryFx, 0.28, 0.72F, 34);
        }

        if (session.wishVfxStage < 2 && fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 8) {
            session.wishVfxStage = 2;
            spawnAstralBeam(new Vector3(poolCenter.add(0, 32.0, 0)),
                    new Vector3(poolCenter.add(0, 0.20, 0)), primaryFx, 0.54, 0.78F, 38);
            spawnWishTwinHelix(poolCenter.add(0, 0.4, 0), secondaryFx, primaryFx, coreFx, rand);
        }

        if (session.wishVfxStage < 3 && fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            session.wishVfxStage = 3;
            spawnAstralBeam(new Vector3(poolCenter.add(0, 34.0, 0)),
                    new Vector3(poolCenter.add(0, 0.12, 0)), coreFx, 0.92, 0.84F, 44);
            spawnAstralBeam(new Vector3(poolCenter.add(0, 30.0, 0)),
                    new Vector3(poolCenter.add(0, 0.15, 0)), primaryFx, 0.44, 0.82F, 38);

            Vector3 origin = new Vector3(poolCenter.add(0, 2.25, 0));
            for (int i = 0; i < 6; i++) {
                double ang = (i / 6.0) * Math.TAU + rand.nextDouble() * 0.35;
                double dist = 2.8 + rand.nextDouble() * 2.4;
                Vector3 target = origin.copy().add(Math.cos(ang) * dist,
                        0.3 + rand.nextDouble() * 2.6, Math.sin(ang) * dist);
                EffectHelper.of(EffectTemplatesAS.LIGHTNING)
                        .spawn(origin.copy())
                        .makeDefault(target)
                        .setBuildTime(2)
                        .setAlpha(0.74F)
                        .color(FXColorFunction.constant(i % 2 == 0 ? primaryFx : secondaryFx))
                        .persistence(FXPersistenceFunction.ALWAYS_PERSIST);
            }

            for (int i = 0; i < 64; i++) {
                Vector3 dir = Vector3.random(rand).normalize().multiply(0.045 + rand.nextDouble() * 0.115);
                dir.setY(Math.abs(dir.getY()) * 0.75 + 0.02);
                float scale = 0.22F + rand.nextFloat() * 0.24F;
                int age = 28 + rand.nextInt(24);
                ColorWrapper moteCol = i % 3 == 0 ? primaryFx : (i % 3 == 1 ? coreFx : secondaryFx);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(origin.copy())
                        .setScale(scale)
                        .setAlpha(0.90F)
                        .color(FXColorFunction.constant(moteCol))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(dir)
                        .setGravity(new Vector3(0, 0.0012, 0))
                        .setMaxAge(age);
                if ((i & 1) == 0) {
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(origin.copy())
                            .setScale(scale * 0.34F)
                            .setAlpha(0.94F)
                            .color(FXColorFunction.WHITE)
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(dir)
                            .setGravity(new Vector3(0, 0.0012, 0))
                            .setMaxAge(age);
                }
            }
        }

        if (fulfillAge < GuidingStarRitual.FULFILL_TRANSMUTE_TICK && session.offeringEntityId >= 0) {
            Entity raw = level.getEntity(session.offeringEntityId);
            if (raw != null && raw.isAlive()) {
                Vec3 nextPos = GuidingStarRitual.offeringSpiralPos(session.offeringStartPos, poolCenter, fulfillAge + 1F);
                raw.setNoGravity(true);
                raw.setDeltaMovement(Vec3.ZERO);
                raw.xo = raw.getX();
                raw.yo = raw.getY();
                raw.zo = raw.getZ();
                raw.setPos(nextPos.x, nextPos.y, nextPos.z);
            }
        } else if (fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK && session.rewardEntityId >= 0
                && !CourtyardCeremonyRegistry.suppressesStandardRewardDescent(session)) {
            Entity raw = level.getEntity(session.rewardEntityId);
            if (raw != null && raw.isAlive()) {
                Vec3 nextPos = GuidingStarRitual.rewardDescentPos(poolCenter, fulfillAge + 1F);
                raw.setNoGravity(true);
                raw.setDeltaMovement(Vec3.ZERO);
                raw.xo = raw.getX();
                raw.yo = raw.getY();
                raw.zo = raw.getZ();
                raw.setPos(nextPos.x, nextPos.y, nextPos.z);
            }
        }
    }

    static void renderStarlightAndCosmos(MultiBufferSource.BufferSource buffers,
                                         Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                         long now, float partial) {
        float time = (now % 24000L) + partial;
        int frame = Math.floorMod((int) (time * 0.5F), STARLIGHT_FRAMES);
        float sv0 = frame / (float) STARLIGHT_FRAMES;
        float sv1 = (frame + 1) / (float) STARLIGHT_FRAMES;
        float blend = GuidingStarEffects.localRealmBlend(partial);

        VertexConsumer starlight = buffers.getBuffer(LIQUID_STARLIGHT);
        VertexConsumer ribbons = buffers.getBuffer(GuidingStarEffects.STARLIGHT_RIBBONS);
        VertexConsumer stars = buffers.getBuffer(GuidingStarEffects.STARLIGHT_STARS);

        for (GuidingStarRitual.ClientSession session : GuidingStarRitual.clientSessions()) {
            float visibility = GuidingStarEffects.sessionVisibility(session, now, partial);
            if (visibility <= 0.01F) continue;

            GuidingStarGeometry geo = session.geometry;
            Vec3 domeCenterWorld = geo.domeCenter();
            int limit = Math.min(session.maxUnlockedNode, geo.nodeCount() - 1);

            for (int i = 0; i <= limit; i++) {
                float tailAndDissolve = GuidingStarEffects.nodeTailAndDissolveAlpha(session, i, now, partial);
                float dissolve = GuidingStarEffects.nodeDissolveProgress(session, i, now, partial);
                if (tailAndDissolve <= 0.01F && (dissolve <= 0F || dissolve >= 1F)) continue;
                float prog = GuidingStarEffects.nodeCondenseProgress(session, i, now, partial);
                if (prog <= 0.005F) continue;
                PathNode node = geo.nodes().get(i);
                float domeFade = GuidingStarEffects.stairDomeFade(node.center(), domeCenterWorld, blend);
                if (domeFade <= 0.01F) continue;
                double yOff = GuidingStarEffects.riseOffset(prog, 2.4) - 0.22 * dissolve * dissolve;

                long unlockTick = session.nodeUnlockTicks[i];
                float shellAlpha = 0F;
                if (unlockTick >= 0L) {
                    float nodeAge = (now - unlockTick) + partial;
                    shellAlpha = visibility * outlineAlpha(nodeAge, 0F, GuidingStarRitual.STEP_CONDENSE_TICKS) * domeFade * tailAndDissolve;
                }
                if (dissolve > 0.02F && dissolve < 0.98F) {
                    float dissolveRim = Mth.sin(dissolve * Mth.PI) * 0.58F * session.nodeDissolveStartAlpha[i] * visibility * domeFade;
                    shellAlpha = Math.max(shellAlpha, dissolveRim);
                }
                if (shellAlpha > 0.01F) {
                    drawCondensingStarlightOutline(ribbons, stars, node.floorBox(), camPos, camRight, camUp,
                            yOff, shellAlpha, time + i * 0.7F, false);
                    drawNodePillarOutlines(ribbons, stars, geo, i, camPos, camRight, camUp,
                            yOff, shellAlpha * 0.88F, time + i * 0.7F);
                }

                float detailAlpha = visibility * GuidingStarEffects.smoothstep(0.18F, 0.75F, prog) * domeFade * tailAndDissolve;
                if (detailAlpha > 0.01F) {
                    drawNodeStarlightDetails(starlight, stars, geo, i, camPos, camRight, camUp,
                            yOff, detailAlpha, sv0, sv1, time);
                }
            }

            if (session.courtyardUnlocked) {
                float courtyardElapsed = Math.max(0F, now - session.courtyardUnlockTick + partial);
                drawCourtyardStarlightAndWish(ribbons, stars, geo, session, camPos, camRight, camUp,
                        courtyardElapsed, visibility, time, now, partial);
            }

            drawGuidingStarWisp(ribbons, stars, session, camPos, camRight, camUp, visibility, time, now, partial);
        }

        buffers.endBatch(LIQUID_STARLIGHT);
        buffers.endBatch(GuidingStarEffects.STARLIGHT_RIBBONS);
        buffers.endBatch(GuidingStarEffects.STARLIGHT_STARS);
        for (GuidingStarRitual.ClientSession session : GuidingStarRitual.clientSessions()) {
            if (session.courtyardUnlocked) {
                CourtyardCeremonyRegistry.drawPostBatch(buffers, session, camPos, camRight, camUp,
                        now, partial, GuidingStarEffects.sessionVisibility(session, now, partial));
            }
        }
    }

    static void drawCondensingStarlightOutline(VertexConsumer ribbons, VertexConsumer stars,
                                               AABB box, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase, boolean spectral) {
        if (alpha <= 0.01F) return;
        double y = box.maxY + yOff;
        Vec3 c0 = new Vec3(box.minX, y, box.minZ).subtract(camPos);
        Vec3 c1 = new Vec3(box.maxX, y, box.minZ).subtract(camPos);
        Vec3 c2 = new Vec3(box.maxX, y, box.maxZ).subtract(camPos);
        Vec3 c3 = new Vec3(box.minX, y, box.maxZ).subtract(camPos);
        Vec3 up = new Vec3(0, 0.045, 0);

        Vec3[] corners = {c0, c1, c2, c3};
        for (int i = 0; i < 4; i++) {
            Vec3 top = corners[i];
            Vec3 next = corners[(i + 1) & 3];
            if (spectral) {
                boolean near = top.lengthSqr() < 16 * 16;
                ConstellationRenderer.spectralConnection(stars, top, next, GuidingStarEffects.COLOR_STARLIGHT_BLUE, alpha * 0.84F, near);
                ConstellationRenderer.spectralDrop(stars, top, camRight, GuidingStarEffects.COLOR_STARLIGHT_BLUE, alpha * 0.74F);
            } else {
                Vec3 bot = top.add(0, -1.35, 0);
                StarRainTrail.strip(ribbons, top, next, up, up, GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha * 0.80F, alpha * 0.80F);
                StarRainTrail.strip(ribbons, top, bot, camRight.scale(0.052), camRight.scale(0.015),
                        GuidingStarEffects.COLOR_STARLIGHT_BLUE, alpha * 0.52F, 0F);
            }
            ConstellationRenderer.star(stars, top, camRight, camUp, 0.10 + 0.03 * Mth.sin(phase + i),
                    GuidingStarEffects.COLOR_MOON_WHITE, alpha * 0.76F, 0.35F);
        }
    }

    static void spawnAstralBeam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        StarlightVfxUtil.spawnTransferBeam(from, to, width, width, color, alpha, lifetime, FXAlphaFunction.FADE_OUT);
    }

    private static void spawnWishTwinHelix(Vec3 center, ColorWrapper colorA, ColorWrapper colorB,
                                           ColorWrapper coreColor, RandomSource rand) {
        double startPhase = rand.nextDouble() * Math.TAU;
        int motes = 28;
        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angle0 = startPhase + (strandA ? 0.0 : Math.PI) + i * 0.48;
            double y0 = 0.05 + (i / (double) motes) * 0.55;
            double r0 = 1.15 + (rand.nextDouble() - 0.5) * 0.18;
            double angVel = (strandA ? 1.0 : -1.0) * (4.0 + rand.nextDouble() * 0.7);
            int maxAge = 24 + rand.nextInt(8);

            Vec3 spawnPos = center.add(Math.cos(angle0) * r0, y0, Math.sin(angle0) * r0);
            VFXFacingParticle mote = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(spawnPos));
            mote.position((fx, p, motion) -> {
                float prog = Mth.clamp(fx.getAge() / (float) maxAge, 0F, 1F);
                double ease = 1.0 - (1.0 - prog) * (1.0 - prog);
                double ang = angle0 + angVel * ease;
                double rad = r0 * (1.0 - 0.72 * prog);
                double y = y0 + 2.35 * ease;
                return new Vector3(center.x + Math.cos(ang) * rad, center.y + y, center.z + Math.sin(ang) * rad);
            });
            ColorWrapper color = i % 5 == 0 ? coreColor : (strandA ? colorA : colorB);
            mote.setScale(0.11F + rand.nextFloat() * 0.07F)
                    .setAlpha(0.90F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    private static void drawNodeStarlightDetails(VertexConsumer starlight, VertexConsumer stars,
                                                 GuidingStarGeometry geo, int nodeIdx, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                 double yOff, float alpha, float sv0, float sv1, float time) {
        if (alpha <= 0.01F) return;
        PathNode node = geo.nodes().get(nodeIdx);
        double topY = node.center().y + yOff;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX();
        double fz = dir.getStepZ();
        double rx = -fz;
        double rz = fx;

        if (node.kind() == NodeKind.LANDING) {
            Direction closedA = node.inDir();
            Direction closedB = node.outDir().getOpposite();
            double cornerX = cx + (closedA.getStepX() + closedB.getStepX()) * 2.0;
            double cornerZ = cz + (closedA.getStepZ() + closedB.getStepZ()) * 2.0;
            Vec3 beacon = new Vec3(cornerX, topY + 3.45 + 0.06 * Mth.sin(time * 0.09F + node.index()), cornerZ).subtract(camPos);
            ConstellationRenderer.star(stars, beacon, camRight, camUp, 0.24, GuidingStarEffects.COLOR_CHAMPAGNE_GOLD, alpha, 0.65F);

            Direction openEntry = node.inDir().getOpposite();
            Direction openExit = node.outDir();
            double innerX = cx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
            double innerZ = cz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
            Vec3 innerLantern = new Vec3(innerX, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F + node.index() + 1.5F), innerZ).subtract(camPos);
            ConstellationRenderer.star(stars, innerLantern, camRight, camUp, 0.16, GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            for (int row = -1; row <= 1; row++) {
                double rowX = cx + fx * row;
                double rowZ = cz + fz * row;
                drawHorizontalTexQuad(starlight, camPos, rowX - 0.5, rowZ - 0.5, rowX + 0.5, rowZ + 0.5,
                        topY - 0.0625, 0F, sv0, 1F, sv1, 0xDCF4FF, alpha * 0.90F);
                if (row == -1) {
                    for (int side : new int[]{-2, 2}) {
                        Vec3 lantern = new Vec3(rowX + rx * side, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F), rowZ + rz * side).subtract(camPos);
                        ConstellationRenderer.star(stars, lantern, camRight, camUp, 0.16, GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
                    }
                }
            }
            return;
        }

        drawHorizontalTexQuad(starlight, camPos, cx - 0.5, cz - 0.5, cx + 0.5, cz + 0.5,
                topY - 0.0625, 0F, sv0, 1F, sv1, 0xDCF4FF, alpha * 0.90F);
        float svMid = Mth.lerp(0.5F, sv0, sv1);
        boolean alongX = dir.getStepX() != 0;
        if (alongX) {
            double frontX = dir.getStepX() > 0 ? cx - 0.504 : cx + 0.504;
            drawVerticalXQuad(starlight, camPos, frontX, topY - 0.5625, topY - 0.0625,
                    cz - 0.5, cz + 0.5, 0F, sv0, 1F, svMid, 0xC6ECFF, alpha * 0.80F);
        } else {
            double frontZ = dir.getStepZ() > 0 ? cz - 0.504 : cz + 0.504;
            drawVerticalZQuad(starlight, camPos, frontZ, topY - 0.5625, topY - 0.0625,
                    cx - 0.5, cx + 0.5, 0F, sv0, 1F, svMid, 0xC6ECFF, alpha * 0.80F);
        }

        if (GuidingStarVoxelRenderer.isStepPillar(geo, nodeIdx)) {
            for (int side : new int[]{-2, 2}) {
                Vec3 lantern = new Vec3(cx + rx * side, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F + node.index()),
                        cz + rz * side).subtract(camPos);
                ConstellationRenderer.star(stars, lantern, camRight, camUp, 0.16, GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
            }
        }
    }

    private static void drawCourtyardStarlightAndWish(VertexConsumer ribbons, VertexConsumer stars,
                                                      GuidingStarGeometry geo, GuidingStarRitual.ClientSession session,
                                                      Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                      float courtyardElapsed, float visibility,
                                                      float time, long now, float partial) {
        Vec3 center = geo.courtyardCenter();
        Vec3 arch = geo.archCenter();
        double summitY = geo.summitY();
        double zoneRadius = GuidingStarGeometry.SANCTUARY_RADIUS;

        Direction face = geo.courtyardFacing();
        double rx = -face.getStepZ();
        double rz = face.getStepX();
        float wave1 = GuidingStarEffects.waveProgress(courtyardElapsed, 0F, 22F);
        if (wave1 > 0.01F) {
            double yOff1 = GuidingStarEffects.riseOffset(wave1, 3.0);
            double y1 = summitY + yOff1;
            float out1 = visibility * outlineAlpha(courtyardElapsed, 0F, 22F) * 0.82F;
            if (out1 > 0.01F) {
                double halfX = face.getStepX() != 0 ? 0.55 : 2.5;
                double halfZ = face.getStepZ() != 0 ? 0.55 : 2.5;
                AABB archBox = new AABB(arch.x - halfX, summitY, arch.z - halfZ,
                        arch.x + halfX, summitY + 6.5, arch.z + halfZ);
                drawCondensingStarlightOutline(ribbons, stars, archBox, camPos, camRight, camUp,
                        yOff1, out1, time, false);
            }
            float alpha1 = visibility * GuidingStarEffects.smoothstep(0.25F, 0.80F, wave1);
            Vec3 archStar = new Vec3(arch.x, y1 + 7.55 + 0.08 * Mth.sin(time * 0.07F), arch.z).subtract(camPos);
            ConstellationRenderer.star(stars, archStar, camRight, camUp, 0.32, GuidingStarEffects.COLOR_CHAMPAGNE_GOLD, alpha1, 0.72F);
        }

        double[] floorBounds = {-12.5, -10.5, -4.5, 4.5, 10.5, 12.5};
        for (int ix = 0; ix < 5; ix++) {
            double x0 = center.x + floorBounds[ix];
            double x1 = center.x + floorBounds[ix + 1];
            double mx = (x0 + x1) * 0.5;
            for (int iz = 0; iz < 5; iz++) {
                double z0 = center.z + floorBounds[iz];
                double z1 = center.z + floorBounds[iz + 1];
                double mz = (z0 + z1) * 0.5;
                float delay = 10F + (float) (Math.hypot(mx - arch.x, mz - arch.z) * 1.15);
                float out2 = visibility * outlineAlpha(courtyardElapsed, delay, 18F) * 0.76F;
                if (out2 <= 0.01F) continue;
                float wave2 = GuidingStarEffects.waveProgress(courtyardElapsed, delay, 18F);
                AABB panelBox = new AABB(x0, summitY - 1.0, z0, x1, summitY, z1);
                drawCondensingStarlightOutline(ribbons, stars, panelBox, camPos, camRight, camUp,
                        GuidingStarEffects.riseOffset(wave2, 2.8), out2, time + ix * 0.9F + iz * 1.3F, false);
            }
        }

        Direction entranceSide = face.getOpposite();
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                if (!GuidingStarVoxelRenderer.isCourtyardPillarPost(gx, gz)) continue;
                double px = center.x + gx;
                double pz = center.z + gz;
                float delay = 26F + (float) (Math.hypot(px - arch.x, pz - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(courtyardElapsed, delay, 18F) * 0.78F;
                if (out3 > 0.01F) {
                    float wave3 = GuidingStarEffects.waveProgress(courtyardElapsed, delay, 18F);
                    AABB postBox = new AABB(px - 0.5, summitY, pz - 0.5, px + 0.5, summitY + 2.0, pz + 0.5);
                    drawCondensingStarlightOutline(ribbons, stars, postBox, camPos, camRight, camUp,
                            GuidingStarEffects.riseOffset(wave3, 2.5), out3, time + gx * 0.4F + gz * 0.6F, false);
                }
            }
        }

        int[][] railSpans = {{-11, -9}, {-7, -5}, {-3, -1}, {1, 3}, {5, 7}, {9, 11}};
        for (int wallSign : new int[]{-12, 12}) {
            for (int[] span : railSpans) {
                double midX = center.x + (span[0] + span[1]) * 0.5;
                double pz = center.z + wallSign;
                boolean isEntranceWall = entranceSide.getStepZ() != 0 && wallSign == entranceSide.getStepZ() * 12;
                if (isEntranceWall && Math.abs((midX - arch.x) * rx + (pz - arch.z) * rz) < 3.0) continue;
                float delay = 26F + (float) (Math.hypot(midX - arch.x, pz - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(courtyardElapsed, delay, 18F) * 0.66F;
                if (out3 <= 0.01F) continue;
                float wave3 = GuidingStarEffects.waveProgress(courtyardElapsed, delay, 18F);
                AABB railBox = new AABB(center.x + span[0] - 0.5, summitY, pz - 0.35,
                        center.x + span[1] + 0.5, summitY + 1.0, pz + 0.35);
                drawCondensingStarlightOutline(ribbons, stars, railBox, camPos, camRight, camUp,
                        GuidingStarEffects.riseOffset(wave3, 2.5), out3, time + span[0], false);
            }
            for (int[] span : railSpans) {
                double px = center.x + wallSign;
                double midZ = center.z + (span[0] + span[1]) * 0.5;
                boolean isEntranceWall = entranceSide.getStepX() != 0 && wallSign == entranceSide.getStepX() * 12;
                if (isEntranceWall && Math.abs((px - arch.x) * rx + (midZ - arch.z) * rz) < 3.0) continue;
                float delay = 26F + (float) (Math.hypot(px - arch.x, midZ - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(courtyardElapsed, delay, 18F) * 0.66F;
                if (out3 <= 0.01F) continue;
                float wave3 = GuidingStarEffects.waveProgress(courtyardElapsed, delay, 18F);
                AABB railBox = new AABB(px - 0.35, summitY, center.z + span[0] - 0.5,
                        px + 0.35, summitY + 1.0, center.z + span[1] + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, railBox, camPos, camRight, camUp,
                        GuidingStarEffects.riseOffset(wave3, 2.5), out3, time + span[0] + 2.0F, false);
            }
        }

        for (int sx : new int[]{-12, 12}) {
            for (int sz : new int[]{-12, 12}) {
                double px = center.x + sx;
                double pz = center.z + sz;
                float wave3 = GuidingStarEffects.waveProgress(courtyardElapsed, 26F + (float) (Math.hypot(px - arch.x, pz - arch.z) * 0.80), 18F);
                if (wave3 < 0.30F) continue;
                float alpha3 = visibility * GuidingStarEffects.smoothstep(0.30F, 0.85F, wave3);
                Vec3 cornerStar = new Vec3(px, summitY + GuidingStarEffects.riseOffset(wave3, 2.5) + 2.48 + 0.06 * Mth.sin(time * 0.08F + sx + sz), pz).subtract(camPos);
                ConstellationRenderer.star(stars, cornerStar, camRight, camUp, 0.22, GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha3, 0.50F);
            }
        }

        float wave5 = GuidingStarEffects.waveProgress(courtyardElapsed, 44F, 24F);
        Vec3 centerRel = new Vec3(center.x, summitY + 0.04, center.z).subtract(camPos);
        if (wave5 > 0.01F) {
            float alpha5 = visibility * GuidingStarEffects.smoothstep(0.10F, 0.85F, wave5);
            float breathe = 0.88F + 0.12F * Mth.sin(time * 0.07F);
            ConstellationRenderer.horizontalRing(stars, centerRel, zoneRadius + 0.12, 0.036, 2.5,
                    GuidingStarEffects.COLOR_STARLIGHT_CYAN, alpha5 * 0.60F * breathe, RING_SIDES);
            ConstellationRenderer.horizontalRing(stars, centerRel, zoneRadius * 0.55, 0.020, 2.2,
                    GuidingStarEffects.COLOR_MOON_WHITE, alpha5 * 0.42F * breathe, RING_SIDES);
        }

        boolean fulfilling = session.phase == GuidingStarRitual.Phase.FULFILLING;
        float fulfillAge = fulfilling ? (now - session.clientPhaseTick + partial) : -1F;
        Vec3 focusTarget = centerRel.add(0, 2.25, 0);
        if (fulfilling && fulfillAge >= 0F && fulfillAge < GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            focusTarget = GuidingStarRitual.offeringSpiralPos(session.offeringStartPos, center, fulfillAge)
                    .add(0, 0.35, 0).subtract(camPos);
        }

        for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
            float delay4 = 42F + k * 2.2F;
            float wave4 = GuidingStarEffects.waveProgress(courtyardElapsed, delay4, 20F);
            if (wave4 <= 0.01F) continue;
            Vec3 pillarBase = geo.pillarBase(k);
            double yOff4 = GuidingStarEffects.riseOffset(wave4, 3.2);
            float out4 = visibility * outlineAlpha(courtyardElapsed, delay4, 20F) * 0.82F;
            if (out4 > 0.01F) {
                AABB pillarBox = new AABB(pillarBase.x - 0.5, summitY, pillarBase.z - 0.5,
                        pillarBase.x + 0.5, summitY + GuidingStarGeometry.PILLAR_HEIGHT, pillarBase.z + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pillarBox, camPos, camRight, camUp,
                        yOff4, out4, time + k, false);
            }
            float alpha4 = visibility * GuidingStarEffects.smoothstep(0.28F, 0.85F, wave4);
            Vec3 crownPos = pillarBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65 + yOff4
                    + 0.07 * Mth.sin(time * 0.08F + k * 1.1F), 0).subtract(camPos);
            int baseColor = fulfilling
                    ? FastColor.ARGB32.lerp(0.68F, GuidingStarEffects.COLOR_STARLIGHT_CYAN, session.wishPalette.primaryRgb())
                    : GuidingStarEffects.COLOR_STARLIGHT_CYAN;
            int pillarColor = CourtyardCeremonyRegistry.pillarStarColor(session, k, baseColor, now, partial);
            double pillarRadius = CourtyardCeremonyRegistry.pillarStarRadius(session, k, fulfilling ? 0.27 : 0.21, now, partial);
            float pillarFlare = CourtyardCeremonyRegistry.pillarStarFlare(session, k, fulfilling ? 0.88F : 0.48F, now, partial);
            ConstellationRenderer.star(stars, crownPos, camRight, camUp, pillarRadius, pillarColor, alpha4, pillarFlare);

            if (fulfilling && fulfillAge >= 0F && fulfillAge <= GuidingStarRitual.FULFILL_TRANSMUTE_TICK + 6F) {
                float chargeT = Mth.clamp(fulfillAge / GuidingStarRitual.FULFILL_TRANSMUTE_TICK, 0F, 1F);
                float fade = fulfillAge > GuidingStarRitual.FULFILL_TRANSMUTE_TICK
                        ? 1F - (fulfillAge - GuidingStarRitual.FULFILL_TRANSMUTE_TICK) / 6F
                        : GuidingStarEffects.easeOutCubic(chargeT);
                drawConvergingWishStream(ribbons, crownPos, focusTarget, camRight,
                        session.wishPalette.primaryRgb(), session.wishPalette.coreRgb(), fade * alpha4, time, k);
            }
        }

        CourtyardCeremonyRegistry.drawAdditive(ribbons, stars, session, camPos, camRight, camUp, visibility, time, now, partial);

        if (fulfilling && fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            float burstT = Mth.clamp((fulfillAge - GuidingStarRitual.FULFILL_TRANSMUTE_TICK) / 34F, 0F, 1F);
            float expand = 1F - (1F - burstT) * (1F - burstT);
            float burstFade = (1F - burstT) * (1F - burstT);
            double outerR = Mth.lerp(expand, 0.45, 8.8);
            double innerR = Mth.lerp(expand, 0.25, 5.4);
            StarlightDrawUtil.drawWaveRing(ribbons, centerRel.add(0, 0.14, 0), outerR, 1.35, 0.42, 0.28, session.wishPalette.primaryRgb(), burstFade * 0.88F);
            StarlightDrawUtil.drawWaveRing(ribbons, centerRel.add(0, 0.20, 0), innerR, 0.88, 0.28, 0.20, session.wishPalette.coreRgb(), burstFade * 0.92F);
        }
    }

    private static void drawGuidingStarWisp(VertexConsumer ribbons, VertexConsumer stars,
                                            GuidingStarRitual.ClientSession session,
                                            Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                            float visibility, float time, long now, float partial) {
        if (session.phase == GuidingStarRitual.Phase.CEREMONY_WAIT
                || session.phase == GuidingStarRitual.Phase.CEREMONY_ACTIVE
                || session.phase == GuidingStarRitual.Phase.COMPLETED
                || session.phase == GuidingStarRitual.Phase.RETURNING) {
            return;
        }
        float wispVis = visibility;
        if (session.phase == GuidingStarRitual.Phase.FULFILLING) {
            float fulfillAge = Math.max(0F, now - session.clientPhaseTick + partial);
            if (fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) return;
            if (fulfillAge > GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 10F) {
                wispVis *= 1F - (fulfillAge - (GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 10F)) / 10F;
            }
        }
        if (wispVis <= 0.01F) return;
        Vec3 starWorld = session.prevStarPos.lerp(session.starPos, partial);
        Vec3 pos = starWorld.subtract(camPos);

        if (session.starTrail.size() >= 2) {
            List<Vec3> path = new ArrayList<>(session.starTrail.size() + 1);
            for (Vec3 pt : session.starTrail) {
                path.add(pt.subtract(camPos));
            }
            path.add(pos);
            List<Vec3> smooth = TrailCurve.smooth(path);
            if (smooth.size() >= 2) {
                Vec3 prev = smooth.getFirst();
                Vec3 prevSide = ribbonSide(prev, smooth.get(1).subtract(prev), camRight);
                int total = smooth.size() - 1;
                for (int i = 1; i <= total; i++) {
                    Vec3 cur = smooth.get(i);
                    if (cur.distanceToSqr(prev) < 1.0E-5) continue;
                    Vec3 next = i < total ? smooth.get(i + 1) : cur;
                    Vec3 side = ribbonSide(cur, next.subtract(prev), camRight);
                    if (side.dot(prevSide) < 0) {
                        side = side.scale(-1);
                    }
                    float u0 = (i - 1) / (float) total;
                    float u1 = i / (float) total;
                    float w0 = 0.02F + 0.14F * u0 * u0;
                    float w1 = 0.02F + 0.14F * u1 * u1;
                    StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(w0), side.scale(w1),
                            GuidingStarEffects.COLOR_STARLIGHT_CYAN, wispVis * u0 * 0.55F, wispVis * u1 * 0.55F);
                    StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(w0 * 0.40F), side.scale(w1 * 0.40F),
                            GuidingStarEffects.COLOR_MOON_WHITE, wispVis * u0 * 0.90F, wispVis * u1 * 0.90F);
                    prev = cur;
                    prevSide = side;
                }
            }
        }

        float pulse = 0.90F + 0.12F * Mth.sin(time * 0.14F);
        drawTiltedRing(ribbons, pos, 0.48 * pulse, 0.028, time * 0.055F, 0.52F, GuidingStarEffects.COLOR_STARLIGHT_CYAN, wispVis * 0.82F);
        drawTiltedRing(ribbons, pos, 0.66 * pulse, 0.022, -time * 0.042F, -0.68F, GuidingStarEffects.COLOR_CHAMPAGNE_GOLD, wispVis * 0.72F);

        float beckon = (time * 0.032F) % 1.0F;
        double beckonR = 0.35 + GuidingStarEffects.easeOutCubic(beckon) * 1.15;
        float beckonAlpha = wispVis * (1F - beckon) * (1F - beckon) * 0.52F;
        ConstellationRenderer.horizontalRing(stars, pos.add(0, -0.55, 0), beckonR, 0.018, 2.4,
                GuidingStarEffects.COLOR_STARLIGHT_CYAN, beckonAlpha, RING_SIDES);

        Vec3 diagRight = camRight.add(camUp).normalize();
        Vec3 diagUp = camUp.subtract(camRight).normalize();
        ConstellationRenderer.star(stars, pos, diagRight, diagUp, 0.24 * pulse, GuidingStarEffects.COLOR_CHAMPAGNE_GOLD, wispVis * 0.88F, 0.55F);
        ConstellationRenderer.star(stars, pos, camRight, camUp, 0.36 * pulse, GuidingStarEffects.COLOR_MOON_WHITE, wispVis, 0.95F);
    }

    private static void drawNodePillarOutlines(VertexConsumer ribbons, VertexConsumer stars,
                                               GuidingStarGeometry geo, int nodeIdx,
                                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase) {
        PathNode node = geo.nodes().get(nodeIdx);
        double topY = node.center().y;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX();
        double fz = dir.getStepZ();
        double rx = -fz;
        double rz = fx;

        if (node.kind() == NodeKind.LANDING) {
            Direction closedA = node.inDir();
            Direction closedB = node.outDir().getOpposite();
            double outerX = cx + (closedA.getStepX() + closedB.getStepX()) * 2.0;
            double outerZ = cz + (closedA.getStepZ() + closedB.getStepZ()) * 2.0;
            AABB outerPillar = new AABB(outerX - 0.5, topY, outerZ - 0.5, outerX + 0.5, topY + 3.0, outerZ + 0.5);
            drawCondensingStarlightOutline(ribbons, stars, outerPillar, camPos, camRight, camUp, yOff, alpha, phase + 0.5F, false);

            Direction openEntry = node.inDir().getOpposite();
            Direction openExit = node.outDir();
            double innerX = cx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
            double innerZ = cz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
            AABB innerPillar = new AABB(innerX - 0.5, topY, innerZ - 0.5, innerX + 0.5, topY + 2.0, innerZ + 0.5);
            drawCondensingStarlightOutline(ribbons, stars, innerPillar, camPos, camRight, camUp, yOff, alpha, phase + 1.1F, false);
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            double rowX = cx - fx;
            double rowZ = cz - fz;
            for (int side : new int[]{-2, 2}) {
                double px = rowX + rx * side;
                double pz = rowZ + rz * side;
                AABB pillar = new AABB(px - 0.5, topY, pz - 0.5, px + 0.5, topY + 2.0, pz + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pillar, camPos, camRight, camUp, yOff, alpha, phase + side, false);
            }
            return;
        }

        if (GuidingStarVoxelRenderer.isStepPillar(geo, nodeIdx)) {
            for (int side : new int[]{-2, 2}) {
                double px = cx + rx * side;
                double pz = cz + rz * side;
                AABB pillar = new AABB(px - 0.5, topY, pz - 0.5, px + 0.5, topY + 2.0, pz + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pillar, camPos, camRight, camUp, yOff, alpha, phase + side, false);
            }
        }
    }

    private static float outlineAlpha(float elapsed, float delay, float riseDuration) {
        float u = (elapsed - delay) / (riseDuration * 1.25F);
        if (u <= 0F || u >= 1F) return 0F;
        if (u < 0.25F) {
            return GuidingStarEffects.smoothstep(0F, 0.25F, u);
        }
        if (u < 0.65F) {
            return 1F;
        }
        float fade = 1F - (u - 0.65F) / 0.35F;
        return fade * fade;
    }

    private static void drawConvergingWishStream(VertexConsumer ribbons, Vec3 start, Vec3 end, Vec3 camRight,
                                                 int primaryRgb, int coreRgb, float alpha, float time, int index) {
        if (alpha <= 0.01F) return;
        Vec3 mid = start.lerp(end, 0.5).add(0, 1.45 + 0.25 * Mth.sin(time * 0.12F + index), 0);
        int steps = 14;
        Vec3 prev = start;
        Vec3 prevSide = ribbonSide(prev, bezier(start, mid, end, 1F / steps).subtract(prev), camRight);
        for (int i = 1; i <= steps; i++) {
            float u = i / (float) steps;
            Vec3 cur = bezier(start, mid, end, u);
            Vec3 next = i < steps ? bezier(start, mid, end, (i + 1) / (float) steps) : cur;
            Vec3 side = ribbonSide(cur, next.subtract(prev), camRight);
            if (side.dot(prevSide) < 0) {
                side = side.scale(-1);
            }
            float prof = 0.45F + 0.55F * Mth.sin(u * Mth.PI);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(0.11 * prof), side.scale(0.11 * prof),
                    primaryRgb, alpha * 0.45F, alpha * 0.45F);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(0.036 * prof), side.scale(0.036 * prof),
                    coreRgb, alpha * 0.92F, alpha * 0.92F);
            prev = cur;
            prevSide = side;
        }
    }

    private static void drawTiltedRing(VertexConsumer ribbons, Vec3 center, double radius, double halfWidth,
                                       float yaw, float tilt, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double cosY = Math.cos(yaw);
        double sinY = Math.sin(yaw);
        double cosT = Math.cos(tilt);
        double sinT = Math.sin(tilt);
        Vec3 basisU = new Vec3(cosY, 0, sinY);
        Vec3 basisV = new Vec3(-sinY * cosT, sinT, cosY * cosT);
        int segs = 28;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            Vec3 n0 = basisU.scale(Math.cos(a0)).add(basisV.scale(Math.sin(a0)));
            Vec3 n1 = basisU.scale(Math.cos(a1)).add(basisV.scale(Math.sin(a1)));
            StarRainTrail.strip(ribbons, center.add(n0.scale(radius)), center.add(n1.scale(radius)),
                    n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    private static void drawHorizontalTexQuad(VertexConsumer consumer, Vec3 camPos,
                                              double x0, double z0, double x1, double z1, double y,
                                              float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double ay = y - camPos.y;
        GuidingStarVoxelRenderer.texQuad(consumer, x0 - camPos.x, ay, z0 - camPos.z,
                x0 - camPos.x, ay, z1 - camPos.z,
                x1 - camPos.x, ay, z1 - camPos.z,
                x1 - camPos.x, ay, z0 - camPos.z, u0, v0, u1, v1, GuidingStarEffects.color(rgb, alpha));
    }

    private static void drawVerticalXQuad(VertexConsumer consumer, Vec3 camPos, double x,
                                          double y0, double y1, double z0, double z1,
                                          float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double ax = x - camPos.x;
        GuidingStarVoxelRenderer.texQuad(consumer, ax, y1 - camPos.y, z0 - camPos.z,
                ax, y0 - camPos.y, z0 - camPos.z,
                ax, y0 - camPos.y, z1 - camPos.z,
                ax, y1 - camPos.y, z1 - camPos.z, u0, v0, u1, v1, GuidingStarEffects.color(rgb, alpha));
    }

    private static void drawVerticalZQuad(VertexConsumer consumer, Vec3 camPos, double z,
                                          double y0, double y1, double x0, double x1,
                                          float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double az = z - camPos.z;
        GuidingStarVoxelRenderer.texQuad(consumer, x0 - camPos.x, y1 - camPos.y, az,
                x0 - camPos.x, y0 - camPos.y, az,
                x1 - camPos.x, y0 - camPos.y, az,
                x1 - camPos.x, y1 - camPos.y, az, u0, v0, u1, v1, GuidingStarEffects.color(rgb, alpha));
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float prog) {
        float inv = 1F - prog;
        return a.scale(inv * inv).add(b.scale(2F * inv * prog)).add(c.scale(prog * prog));
    }

    private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 camRight) {
        Vec3 dir = tangent.lengthSqr() > 1.0E-6 ? tangent.normalize() : new Vec3(0, 1, 0);
        Vec3 toCam = point.lengthSqr() > 1.0E-6 ? point.normalize().scale(-1) : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0E-5) {
            side = camRight;
        }
        return side.normalize();
    }
}
