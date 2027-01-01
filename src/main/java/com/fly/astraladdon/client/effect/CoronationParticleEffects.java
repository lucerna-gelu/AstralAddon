package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.guidingstar.Coronation;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXMotionFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static com.fly.astraladdon.common.guidingstar.Coronation.CLIMAX;
import static com.fly.astraladdon.common.guidingstar.Coronation.COUNT;

class CoronationParticleEffects {

    static void spawnSkyToPillarParticles(GuidingStarGeometry geo, int index, Vec3 pillarCrown,
                                          BaseConstellation cst, ColorWrapper col, ColorWrapper bright,
                                          RandomSource rand, int count) {
        CoronationCeremonyRenderer.SkySlot slot = CoronationCeremonyRenderer.matchSkySlotsToPillars(geo)[index];
        Vec3 domeCenterWorld = geo.courtyardCenter().add(0, 2.0, 0);
        List<StarLocation> starList = new ArrayList<>(cst.getStars());
        if (starList.isEmpty()) return;

        Vector3 targetVec = new Vector3(pillarCrown);
        for (int i = 0; i < count; i++) {
            StarLocation starLoc = starList.get(rand.nextInt(starList.size()));
            Vec3 origin = CoronationCeremonyRenderer.skyStarWorld(domeCenterWorld, slot.yaw(), slot.pitch(), starLoc);
            Vec3 toPillar = pillarCrown.subtract(origin);
            double dist = Math.max(1.0, toPillar.length());
            Vec3 dir = toPillar.scale(1.0 / dist);
            Vec3 perp = dir.cross(new Vec3(0, 1, 0));
            if (perp.lengthSqr() < 1.0E-4) {
                perp = new Vec3(1, 0, 0);
            }
            perp = perp.normalize();

            double speed = 1.05 + rand.nextDouble() * 0.45;
            double scatter = (rand.nextDouble() - 0.5) * 0.42;
            Vector3 launchVel = new Vector3(
                    dir.x * speed + perp.x * scatter,
                    dir.y * speed + (rand.nextDouble() - 0.5) * 0.28,
                    dir.z * speed + perp.z * scatter);
            Vector3 spawnPos = new Vector3(
                    origin.x + (rand.nextDouble() - 0.5) * 0.7,
                    origin.y + (rand.nextDouble() - 0.5) * 0.7,
                    origin.z + (rand.nextDouble() - 0.5) * 0.7);
            float scale = 0.34F + rand.nextFloat() * 0.22F;
            int maxAge = 24 + rand.nextInt(9);
            ColorWrapper tint = (i % 3 == 0) ? ColorWrapper.WHITE : (i % 2 == 0 ? bright : col);

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawnPos)
                    .color(FXColorFunction.constant(tint))
                    .setAlpha(0.92F)
                    .alpha(FXAlphaFunction.proximity(targetVec::copy, 1.55F))
                    .setScale(scale)
                    .setMotion(launchVel)
                    .motion(FXMotionFunction.target(targetVec::copy, 0.21F))
                    .setMaxAge(maxAge);

            if (tint != ColorWrapper.WHITE) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(spawnPos.copy())
                        .color(FXColorFunction.WHITE)
                        .setAlpha(0.95F)
                        .alpha(FXAlphaFunction.proximity(targetVec::copy, 1.55F))
                        .setScale(scale * 0.38F)
                        .setMotion(launchVel.copy())
                        .motion(FXMotionFunction.target(targetVec::copy, 0.21F))
                        .setMaxAge(maxAge);
            }
        }
    }

    static void tickCourtyardBladeWake(ClientSession session, Level level, Vec3 center, long now,
                                       RandomSource rand, boolean intense, double omega) {
        AABB box = new AABB(center, center).inflate(12.5);
        List<AstralBladeEntity> blades = level.getEntitiesOfClass(AstralBladeEntity.class, box,
                blade -> blade.isAlive() && !blade.isEcho() && blade.visualOwner() == session.ownerId
                        && !blade.isRecalled() && !blade.isVoidHidden());
        if (blades.isEmpty()) return;
        for (AstralBladeEntity blade : blades) {
            Vec3 bladePos = blade.position();
            double dx = bladePos.x - center.x;
            double dz = bladePos.z - center.z;
            double rad = Math.hypot(dx, dz);
            if (rad < 4.8) continue;
            double headAng = Math.atan2(dz, dx);
            double hiltAng = headAng - 0.36 / rad;
            int wakeCount = intense ? 4 : 2;
            boolean dark = blade.isDarkTwin();
            for (int w = 0; w < wakeCount; w++) {
                double backAng = hiltAng - (w / (double) wakeCount) * omega * 0.85;
                double px = center.x + Math.cos(backAng) * rad;
                double pz = center.z + Math.sin(backAng) * rad;
                double bx = Math.sin(backAng);
                double bz = -Math.cos(backAng);
                ColorWrapper col = dark
                        ? (w == 0 ? ColorWrapper.of(206, 180, 255) : ColorWrapper.of(108, 62, 235))
                        : (w == 0 ? ColorWrapper.WHITE : CoronationEffects.ORDER[(int) ((now + w * 3L) % COUNT)].constellation().getConstellationColor().brighter());
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(
                                px + (rand.nextDouble() - 0.5) * 0.22,
                                bladePos.y + (rand.nextDouble() - 0.5) * 0.14,
                                pz + (rand.nextDouble() - 0.5) * 0.22))
                        .color(FXColorFunction.constant(col))
                        .setAlpha(intense ? 0.90F : 0.72F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setScale((intense ? 0.24F : 0.17F) + rand.nextFloat() * 0.12F)
                        .setMotion(new Vector3(
                                bx * 0.08 + (rand.nextDouble() - 0.5) * 0.03,
                                (rand.nextDouble() - 0.5) * 0.02,
                                bz * 0.08 + (rand.nextDouble() - 0.5) * 0.03))
                        .setMaxAge(16 + rand.nextInt(10));
            }
        }
    }

    static void tickReturnVisitActivePillars(ClientSession session, GuidingStarGeometry geo,
                                             Level level, long now, RandomSource rand) {
        long courtyardAge = now - session.courtyardUnlockTick;
        if (courtyardAge < 54L) return;
        for (int i = 0; i < COUNT; i++) {
            if (!CoronationEffects.isConstellationActiveInSky(level, i)) continue;
            Vec3 pillarBase = geo.pillarBase(i);
            ColorWrapper col = CoronationEffects.ORDER[i].constellation().getConstellationColor();
            ColorWrapper bright = col.brighter();

            if ((now + i * 3L) % 32L == 0L) {
                StarlightVfxUtil.spawnAstralPillar(pillarBase.add(0, -24.0, 0), pillarBase.add(0, 34.0, 0),
                        2.25, 2.25, 1.20, 1.20, col, bright, 0.28F, 0.20F, 58, 54, FXAlphaFunction.PYRAMID);
            }
            if ((now + i) % 8L == 0L) {
                Vector3 at = new Vector3(
                        pillarBase.x + (rand.nextDouble() - 0.5) * 1.4,
                        pillarBase.y + GuidingStarGeometry.PILLAR_HEIGHT - 0.8 + rand.nextDouble() * 1.6,
                        pillarBase.z + (rand.nextDouble() - 0.5) * 1.4);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(at)
                        .color(FXColorFunction.constant(rand.nextFloat() < 0.3F ? ColorWrapper.WHITE : bright))
                        .setScale(0.16F + rand.nextFloat() * 0.10F)
                        .setAlpha(0.68F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(0, 0.028 + rand.nextDouble() * 0.02, 0))
                        .setMaxAge(26 + rand.nextInt(14));
            }
        }
    }

    static void spawnPlayerOrbitRings(Vec3 playerCenter, long age, int seated, int count, RandomSource rand) {
        double[] radii = {1.15, 1.62, 2.08};
        for (int i = 0; i < count; i++) {
            int planeIdx = rand.nextInt(radii.length);
            double rad = radii[planeIdx];
            double tiltX = Math.sin(age * 0.025 + planeIdx * 2.1) * 0.65;
            double tiltZ = Math.cos(age * 0.021 + planeIdx * 1.7) * 0.65;
            double theta = rand.nextDouble() * Math.TAU;
            double lx = Math.cos(theta) * rad;
            double lz = Math.sin(theta) * rad;
            double ly = lx * Math.sin(tiltZ) + lz * Math.sin(tiltX);
            Vector3 spawn = new Vector3(playerCenter.x + lx, playerCenter.y + ly, playerCenter.z + lz);
            Vector3 tangent = new Vector3(-Math.sin(theta) * 0.024, (rand.nextDouble() - 0.5) * 0.012, Math.cos(theta) * 0.024);

            ColorWrapper col = CoronationEffects.ORDER[rand.nextInt(seated)].constellation().getConstellationColor().brighter();
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawn)
                    .color(FXColorFunction.constant(rand.nextInt(3) == 0 ? ColorWrapper.WHITE : col))
                    .setAlpha(0.72F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setScale(0.20F + rand.nextFloat() * 0.14F)
                    .setMotion(tangent)
                    .setMaxAge(34 + rand.nextInt(16));
        }
    }

    static void tickCentralPillarVfx(Vec3 center, long now, boolean inFinale, boolean postClimax, RandomSource rand) {
        if (now % 18 == 0) {
            double outerW = inFinale ? 2.40 : 1.80;
            double coreW = inFinale ? 0.96 : 0.68;
            float outerAlpha = postClimax ? 0.30F : (inFinale ? 0.48F : 0.38F);
            float coreAlpha = postClimax ? 0.34F : (inFinale ? 0.54F : 0.42F);
            int maxAge = inFinale ? 44 : 30;

            StarlightVfxUtil.spawnAstralPillar(
                    center.add(0, CoronationEffects.BEAM_BOTTOM_OFFSET, 0),
                    center.add(0, CoronationEffects.BEAM_TOP_OFFSET, 0),
                    outerW, outerW, coreW, coreW,
                    CoronationEffects.SOVEREIGN_BEAM_OUTER, CoronationEffects.SOVEREIGN_BEAM_CORE,
                    outerAlpha, coreAlpha, maxAge, maxAge - 2, FXAlphaFunction.PYRAMID);
        }

        int motes = inFinale ? 4 : 2;
        for (int i = 0; i < motes; i++) {
            double ang = rand.nextDouble() * Math.TAU;
            double rad = 0.25 + rand.nextDouble() * (inFinale ? 1.65 : 1.20);
            Vector3 pos = new Vector3(
                    center.x + Math.cos(ang) * rad,
                    center.y + 0.1 + rand.nextDouble() * 1.4,
                    center.z + Math.sin(ang) * rad);
            float scale = 0.22F + rand.nextFloat() * 0.18F;
            int maxAge = 34 + rand.nextInt(18);
            Vector3 vel = new Vector3(
                    -Math.sin(ang) * 0.028,
                    0.075 + rand.nextDouble() * 0.055,
                    Math.cos(ang) * 0.028);
            ColorWrapper color = i == 0 && rand.nextFloat() < 0.25F
                    ? CoronationEffects.SOVEREIGN_GOLD
                    : CoronationEffects.SOVEREIGN_BEAM_OUTER;
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos)
                    .color(FXColorFunction.constant(color))
                    .setScale(scale)
                    .setAlpha(0.80F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(maxAge);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos.copy())
                    .color(FXColorFunction.WHITE)
                    .setScale(scale * 0.36F)
                    .setAlpha(0.88F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(maxAge);
        }
    }

    static void spawnPersistentHeavenEarthBeam(Vec3 pillarBase, ColorWrapper col, ColorWrapper bright, boolean finaleBoost) {
        double outerW = finaleBoost ? 2.95 : 2.55;
        double coreW = finaleBoost ? 1.65 : 1.40;
        float outerAlpha = finaleBoost ? 0.50F : 0.42F;
        float coreAlpha = finaleBoost ? 0.42F : 0.34F;

        StarlightVfxUtil.spawnAstralPillar(
                pillarBase.add(0, CoronationEffects.BEAM_BOTTOM_OFFSET, 0),
                pillarBase.add(0, CoronationEffects.BEAM_TOP_OFFSET, 0),
                outerW, outerW, coreW, coreW, col, bright, outerAlpha, coreAlpha, 48, 46, FXAlphaFunction.PYRAMID);
    }

    static void spawnPillarBurstEruption(Vec3 pillarBase, ColorWrapper col, ColorWrapper bright, RandomSource rand) {
        Vec3 crown = pillarBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);

        StarlightVfxUtil.spawnAstralPillar(
                pillarBase.add(0, CoronationEffects.BEAM_BOTTOM_OFFSET, 0),
                pillarBase.add(0, CoronationEffects.BEAM_TOP_OFFSET, 0),
                3.50, 3.30, 1.95, 1.80, col, bright, 0.76F, 0.70F, 34, 30, FXAlphaFunction.FADE_OUT);

        spawnPersistentHeavenEarthBeam(pillarBase, col, bright, false);

        EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                .spawn(new Vector3(crown))
                .color(FXColorFunction.constant(bright))
                .setScale(2.35F)
                .setAlpha(0.92F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(28);

        for (int i = 0; i < 24; i++) {
            double ang = rand.nextDouble() * Math.TAU;
            double rad = 0.55 + rand.nextDouble() * 0.55;
            double height = rand.nextDouble() * (GuidingStarGeometry.PILLAR_HEIGHT + 1.4);
            Vector3 pos = new Vector3(pillarBase.x + Math.cos(ang) * rad, pillarBase.y + height, pillarBase.z + Math.sin(ang) * rad);
            Vector3 vel = new Vector3(Math.cos(ang) * 0.035, 0.09 + rand.nextDouble() * 0.10, Math.sin(ang) * 0.035);
            float scale = 0.24F + rand.nextFloat() * 0.20F;
            int age = 24 + rand.nextInt(16);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos)
                    .color(FXColorFunction.constant(i % 4 == 0 ? ColorWrapper.WHITE : bright))
                    .setScale(scale)
                    .setAlpha(0.88F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(age);
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(pos.copy())
                        .color(FXColorFunction.WHITE)
                        .setScale(scale * 0.35F)
                        .setAlpha(0.92F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(vel)
                        .setMaxAge(age);
            }
        }
    }

    static void spawnHomingParticlesToPlayer(Vec3 pillarBase, Vector3 playerTarget,
                                             ColorWrapper col, ColorWrapper bright,
                                             RandomSource rand, int count) {
        Vec3 toCenter = new Vec3(playerTarget.getX() - pillarBase.x, 0, playerTarget.getZ() - pillarBase.z);
        Vec3 inward = toCenter.lengthSqr() > 1.0E-4 ? toCenter.normalize() : new Vec3(0, 0, 1);
        Vec3 tangent = new Vec3(-inward.z, 0, inward.x);
        FXAlphaFunction<EntityVisualFX> alphaFn = absorbAtOneBlock(playerTarget::copy);

        for (int i = 0; i < count; i++) {
            double height = GuidingStarGeometry.PILLAR_HEIGHT - 1.4 + rand.nextDouble() * 2.4;
            Vector3 spawnPos = new Vector3(
                    pillarBase.x + (rand.nextDouble() - 0.5) * 0.95,
                    pillarBase.y + height,
                    pillarBase.z + (rand.nextDouble() - 0.5) * 0.95);
            double inwardSpeed = 0.28 + rand.nextDouble() * 0.22;
            double side = (rand.nextDouble() - 0.5) * 0.24;
            Vector3 launchVel = new Vector3(
                    inward.x * inwardSpeed + tangent.x * side,
                    0.06 + rand.nextDouble() * 0.14,
                    inward.z * inwardSpeed + tangent.z * side);
            float scale = 0.28F + rand.nextFloat() * 0.16F;
            int maxAge = 58 + rand.nextInt(18);
            ColorWrapper tint = rand.nextBoolean() ? bright : col;

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawnPos)
                    .color(FXColorFunction.constant(tint))
                    .setAlpha(0.92F)
                    .alpha(alphaFn)
                    .setScale(scale)
                    .setMotion(launchVel)
                    .motion(FXMotionFunction.target(playerTarget::copy, 0.165F))
                    .setMaxAge(maxAge);

            if (rand.nextFloat() < 0.65F) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(spawnPos.copy())
                        .color(FXColorFunction.WHITE)
                        .setAlpha(0.92F)
                        .alpha(alphaFn)
                        .setScale(scale * 0.34F)
                        .setMotion(launchVel.copy())
                        .motion(FXMotionFunction.target(playerTarget::copy, 0.165F))
                        .setMaxAge(maxAge);
            }
        }
    }

    static void spawnFinaleSupernova(GuidingStarGeometry geo, Vec3 center, RandomSource rand) {
        Vector3 burstOrigin = new Vector3(center.add(0, Coronation.playerLift(CLIMAX) + Coronation.CHEST_HEIGHT_OFFSET, 0));

        StarlightVfxUtil.spawnAstralPillar(
                center.add(0, CoronationEffects.BEAM_BOTTOM_OFFSET, 0),
                center.add(0, CoronationEffects.BEAM_TOP_OFFSET, 0),
                4.2, 3.8, 1.85, 1.65,
                CoronationEffects.SOVEREIGN_BEAM_OUTER, CoronationEffects.SOVEREIGN_BEAM_CORE,
                0.76F, 0.82F, 68, 58, FXAlphaFunction.FADE_OUT);
        EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                .spawn(burstOrigin.copy())
                .color(FXColorFunction.WHITE)
                .setScale(5.2F)
                .setAlpha(0.98F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(52);

        for (int i = 0; i < COUNT; i++) {
            ColorWrapper col = CoronationEffects.ORDER[i].constellation().getConstellationColor();
            ColorWrapper bright = col.brighter();
            Vec3 pillarBase = geo.pillarBase(i);

            StarlightVfxUtil.spawnAstralPillar(
                    pillarBase.add(0, CoronationEffects.BEAM_BOTTOM_OFFSET, 0),
                    pillarBase.add(0, CoronationEffects.BEAM_TOP_OFFSET, 0),
                    3.30, 3.10, 1.85, 1.70, col, bright, 0.70F, 0.62F, 64, 56, FXAlphaFunction.FADE_OUT);
        }

        for (int i = 0; i < 150; i++) {
            ColorWrapper col = CoronationEffects.ORDER[i % COUNT].constellation().getConstellationColor().brighter();
            Vector3 dir = Vector3.random(rand).normalize().multiply(0.08 + rand.nextDouble() * 0.20);
            dir.setY(dir.getY() * 0.65 + 0.03);
            float scale = 0.24F + rand.nextFloat() * 0.26F;
            int maxAge = 46 + rand.nextInt(34);

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(burstOrigin.copy())
                    .color(FXColorFunction.constant(i % 5 == 0 ? ColorWrapper.WHITE : col))
                    .setScale(scale)
                    .setAlpha(0.92F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, -0.0012, 0))
                    .setMaxAge(maxAge);
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(burstOrigin.copy())
                        .color(FXColorFunction.WHITE)
                        .setScale(scale * 0.34F)
                        .setAlpha(0.95F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(dir)
                        .setGravity(new Vector3(0, -0.0012, 0))
                        .setMaxAge(maxAge);
            }
        }
    }

    private static FXAlphaFunction<EntityVisualFX> absorbAtOneBlock(Supplier<Vector3> targetSupplier) {
        return (fx, alpha, pTicks) -> {
            double dist = fx.getInterpolatedPos(pTicks).distance(targetSupplier.get());
            float lifeRem = 1F - Mth.clamp((fx.getAge() + pTicks) / (float) Math.max(1, fx.getMaxAge()), 0F, 1F);
            float absorb = Mth.clamp((float) ((dist - 0.35) / 0.65), 0F, 1F);
            return alpha * absorb * Math.min(1F, lifeRem * 3.0F);
        };
    }
}
