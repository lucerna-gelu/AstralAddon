package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.DimmedStarEntityRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.StarlightDrawUtil;
import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.DimmedStarEffectPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.ClientProxy;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXPersistenceFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.sound.PlayableSoundInstance;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

public class DimmedStarCeremonyEffects {

    private static final ColorWrapper ICE_WHITE = ColorWrapper.of(220, 244, 255);
    private static final ColorWrapper WARM_GOLD = ColorWrapper.of(246, 220, 146);
    private static final ColorWrapper PURE_WHITE = ColorWrapper.of(255, 253, 248);

    private static final int MAX_WAVES = 64;
    private static final int MAX_RIBBONS = 64;
    private static final List<WaveRing> WAVES = new ArrayList<>();
    private static final List<SpiralRibbon> RIBBONS = new ArrayList<>();

    private static ClientLevel currentLevel;

    public static void clear() {
        currentLevel = null;
        WAVES.clear();
        RIBBONS.clear();
    }

    public static void handle(DimmedStarEffectPacket pkt) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        if (currentLevel != level) {
            clear();
            currentLevel = level;
        }

        long now = level.getGameTime();
        RandomSource rand = level.random;
        Vec3 pos = new Vec3(pkt.x(), pkt.y(), pkt.z());

        switch (pkt.kind()) {
            case DimmedStarEffectPacket.KIND_ARTIFACT_AWAKEN -> playArtifactAwaken(pos, rand);
            case DimmedStarEffectPacket.KIND_LUMEN_PULSE -> playLumenPulse(level, pkt.entityId(), pos, pkt.index(), pkt.flag(), now);
            case DimmedStarEffectPacket.KIND_LUMEN_MERGE_START -> playLumenMergeStart(level, pkt.entityId(), pos, now, rand);
            case DimmedStarEffectPacket.KIND_LUMEN_MERGE_BURST -> playLumenMergeBurst(pos, now, rand);
            case DimmedStarEffectPacket.KIND_CONSTELLATION_CALL -> playConstellationCall(pkt.points(), pos, pkt.index(), now);
            case DimmedStarEffectPacket.KIND_FIVE_STAR_START -> playFiveStarStart(level, pkt.entityId(), pos, pkt.points(), now);
            case DimmedStarEffectPacket.KIND_FIVE_STAR_BURST -> playFiveStarBurst(pos, now, rand);
        }
    }

    public static void tick(ClientLevel level, long now) {
        if (currentLevel != level) {
            clear();
            currentLevel = level;
        }
        WAVES.removeIf(wave -> now - wave.startTick >= wave.duration);
        RIBBONS.removeIf(ribbon -> now - ribbon.startTick > ribbon.duration + 26);
    }

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel level, float partial, long now) {
        if (currentLevel != level || (WAVES.isEmpty() && RIBBONS.isEmpty())) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        VertexConsumer consumer = buffers.getBuffer(RenderTypesAA.QUADS_DEPTH);

        for (WaveRing wave : WAVES) {
            float age = (now - wave.startTick) + partial;
            if (age < 0F || age >= wave.duration) continue;
            float prog = Mth.clamp(age / (float) wave.duration, 0F, 1F);
            float expand = 1F - (1F - prog) * (1F - prog);
            float fade = (1F - prog) * (1F - prog) * wave.peakAlpha;
            double radius = Mth.lerp(expand, wave.startRadius, wave.endRadius);
            double innerTrail = Math.min(0.85, wave.endRadius * 0.24);
            double outerTrail = Math.min(0.32, wave.endRadius * 0.10);
            StarlightDrawUtil.drawWaveRing(consumer, wave.center.subtract(camPos), radius,
                    innerTrail, outerTrail, wave.crestHeight, wave.rgb, fade);
        }

        int samples = 48;
        float trailSpanTicks = 26.0F;
        for (SpiralRibbon ribbon : RIBBONS) {
            Entity entity = currentLevel.getEntity(ribbon.entityId);
            float rawHeadAge;
            float baseTime = ribbon.baseTime;
            if (entity instanceof DimmedStarItemEntity star && star.getCeremonyKind() != DimmedStarItemEntity.CEREMONY_NONE) {
                rawHeadAge = star.getClientCeremonyAge(partial);
                long startTick = star.getClientCeremonyStartTick();
                if (startTick >= 0L) {
                    baseTime = star.tickCount - (now - startTick);
                }
            } else {
                rawHeadAge = (now - ribbon.startTick) + partial;
            }
            if (rawHeadAge <= 0.4F) continue;
            float headAge = Math.min(rawHeadAge, (float) ribbon.duration);
            float tailAge = Math.max(0F, rawHeadAge - trailSpanTicks);
            if (headAge - tailAge < 0.25F) continue;

            float endFade = rawHeadAge > ribbon.duration
                    ? 1F - Mth.clamp((rawHeadAge - ribbon.duration) / 22F, 0F, 1F)
                    : 1F;
            if (endFade <= 0.01F) continue;

            Vec3 liveCenter = entity != null
                    ? entity.getPosition(partial).add(0, 0.42, 0)
                    : ribbon.fallbackOrigin.add(0, ribbon.fiveStar ? 1.40 : 0.75, 0);
            double baseX = liveCenter.x;
            double baseZ = liveCenter.z;
            double startY = ribbon.fallbackOrigin.y + 0.07;
            double liftSpan = ribbon.fiveStar ? 1.40 : 0.75;
            float liftEnd = ribbon.fiveStar
                    ? (float) DimmedStarItemEntity.FIVE_STAR_LIFT_TICKS
                    : (float) DimmedStarItemEntity.LUMEN_MERGE_LIFT_TICKS;

            Vec3[] pts = new Vec3[samples + 1];
            for (int k = 0; k <= samples; k++) {
                float sampleAge = Mth.lerp(k / (float) samples, tailAge, headAge);
                float progress = Mth.clamp(sampleAge / (float) ribbon.duration, 0F, 1F);
                float liftU = Mth.clamp(sampleAge / liftEnd, 0F, 1F);
                float liftEase = liftU * liftU * (3F - 2F * liftU);
                double sampleY = startY + liftSpan * liftEase;
                float[] offset = ribbon.fiveStar
                        ? DimmedStarEntityRenderer.constellationOrbitOffset(ribbon.index, ribbon.count, baseTime + sampleAge, progress)
                        : DimmedStarEntityRenderer.lumenOrbitOffset(ribbon.index, ribbon.count, baseTime + sampleAge, progress);
                pts[k] = new Vec3(baseX + offset[0], sampleY + offset[1], baseZ + offset[2]).subtract(camPos);
            }

            // Compute one shared side vector per vertex so adjacent quads share corner positions.
            float baseWidth = ribbon.fiveStar ? 0.072F : 0.044F;
            Vec3[] sides = new Vec3[samples + 1];
            float[] alphas = new float[samples + 1];
            Vec3 prevSide = null;
            for (int k = 0; k <= samples; k++) {
                Vec3 prevPt = pts[Math.max(0, k - 1)];
                Vec3 nextPt = pts[Math.min(samples, k + 1)];
                Vec3 tangent = nextPt.subtract(prevPt);
                Vec3 side = tangent.cross(pts[k].scale(-1.0));
                if (side.lengthSqr() < 1.0E-6) {
                    side = prevSide != null ? prevSide : new Vec3(0, 1, 0);
                } else {
                    side = side.normalize();
                    if (prevSide != null && side.dot(prevSide) < 0.0) {
                        side = side.scale(-1.0);
                    }
                }
                prevSide = side;

                float u = k / (float) samples;
                float headTaper = u > 0.92F ? 1F - ((u - 0.92F) / 0.08F) * 0.35F : 1F;
                float widthFactor = Mth.sqrt(u) * headTaper;
                sides[k] = side.scale(baseWidth * widthFactor);
                alphas[k] = u * u * 0.80F * endFade;
            }

            for (int k = 0; k < samples; k++) {
                StarRainTrail.strip(consumer, pts[k + 1], pts[k], sides[k + 1], sides[k],
                        ribbon.rgb, alphas[k + 1], alphas[k]);
                StarRainTrail.strip(consumer, pts[k + 1], pts[k], sides[k + 1].scale(0.36), sides[k].scale(0.36),
                        0xFFFFFF, alphas[k + 1] * 0.88F, alphas[k] * 0.88F);
            }
        }

        buffers.endBatch(RenderTypesAA.QUADS_DEPTH);
    }

    private static void addWave(WaveRing wave) {
        if (WAVES.size() >= MAX_WAVES) {
            WAVES.removeFirst();
        }
        WAVES.add(wave);
    }

    private static void addRibbon(SpiralRibbon ribbon) {
        if (RIBBONS.size() >= MAX_RIBBONS) {
            RIBBONS.removeFirst();
        }
        RIBBONS.add(ribbon);
    }

    private static void playArtifactAwaken(Vec3 playerPos, RandomSource rand) {
        Vec3 center = playerPos.add(0, 0.9, 0);
        spawnTwinHelix(center, ICE_WHITE, WARM_GOLD, 16, 0.72, 1.45, 22, rand);
        addWave(new WaveRing(playerPos.add(0, 0.12, 0), 0xB8E4FF, 0.4, 2.6, 0.18, 18,
                currentLevel.getGameTime(), 0.72F));
    }

    private static void playLumenPulse(ClientLevel level, int entityId, Vec3 pos, int lumenIdx, boolean completed, long now) {
        if (lumenIdx < 0 || lumenIdx >= GuidingStarItem.REQUIRED_LUMENS.size()) return;
        long clientTick = ClientProxy.getClientTick();
        ColorWrapper col = GuidingStarItem.REQUIRED_LUMENS.get(lumenIdx).get().getColor(clientTick);
        int rgb = col.getColor() & 0xFFFFFF;

        addWave(new WaveRing(pos.add(0, -0.05, 0), rgb, 0.16, completed ? 1.55 : 1.05,
                0.12, completed ? 18 : 13, now, completed ? 0.78F : 0.48F));

        if (completed) {
            Entity raw = level.getEntity(entityId);
            Vec3 centerPos = raw != null ? raw.position().add(0, 0.42, 0) : pos;
            spawnTransferBeam(new Vector3(centerPos.add(0, -0.25, 0)),
                    new Vector3(centerPos.add(0, 4.4, 0)), col, 0.24, 0.84F, 26);
        }
    }

    private static void playLumenMergeStart(ClientLevel level, int entityId, Vec3 startPos, long now, RandomSource rand) {
        if (SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START)
                    .pos(new Vector3(startPos))
                    .volume(0.75F)
                    .pitch(1.08F)
                    .play();
        }

        Entity raw = level.getEntity(entityId);
        float baseTime = raw != null ? raw.tickCount : 0F;
        long clientTick = ClientProxy.getClientTick();
        int count = GuidingStarItem.REQUIRED_LUMENS.size();
        for (int i = 0; i < count; i++) {
            int rgb = GuidingStarItem.REQUIRED_LUMENS.get(i).get().getColor(clientTick).getColor() & 0xFFFFFF;
            addRibbon(new SpiralRibbon(entityId, startPos, i, count, rgb, baseTime,
                    now, DimmedStarItemEntity.LUMEN_MERGE_TRANSMUTE_TICK, false));
        }

        ClientLevel originLevel = level;
        ClientProxy.scheduleEffectTask(132, () -> {
            if (currentLevel == null || currentLevel != originLevel) return;
            Entity entity = currentLevel.getEntity(entityId);
            Vec3 center = entity != null ? entity.position().add(0, 0.35, 0) : startPos.add(0, 0.75, 0);
            spawnTwinHelix(center, ICE_WHITE, WARM_GOLD, 24, 0.68, 1.35, 48, rand);
        });
    }

    private static void playLumenMergeBurst(Vec3 pos, long now, RandomSource rand) {
        if (SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH)
                    .pos(new Vector3(pos))
                    .volume(0.90F)
                    .pitch(1.18F)
                    .play();
        }

        addWave(new WaveRing(pos.add(0, -0.15, 0), 0xA8DCFF, 0.35, 3.85, 0.24, 28, now, 0.92F));
        addWave(new WaveRing(pos.add(0, -0.10, 0), 0xF0FAFF, 0.20, 2.20, 0.18, 20, now, 0.78F));
        spawnTransferBeam(new Vector3(pos.add(0, -0.4, 0)), new Vector3(pos.add(0, 14.0, 0)), ICE_WHITE, 0.34, 0.76F, 40);

        for (int i = 0; i < 38; i++) {
            Vector3 dir = Vector3.random(rand).normalize().multiply(0.035 + rand.nextDouble() * 0.085);
            dir.setY(Math.abs(dir.getY()) * 0.7 + 0.015);
            ColorWrapper color = i % 4 == 0 ? WARM_GOLD : (i % 2 == 0 ? PURE_WHITE : ICE_WHITE);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(pos))
                    .setScale(0.16F + rand.nextFloat() * 0.14F)
                    .setAlpha(0.88F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, 0.0012, 0))
                    .setMaxAge(24 + rand.nextInt(18));
        }
    }

    private static void playConstellationCall(List<BlockPos> points, Vec3 starPos, int cstIdx, long now) {
        if (cstIdx < 0 || cstIdx >= DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size()) return;
        BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(cstIdx).get();
        ColorWrapper col = cst.getConstellationColor().brighter();
        int rgb = col.getColor() & 0xFFFFFF;

        if (!points.isEmpty()) {
            BlockPos crystalPos = points.getFirst();
            spawnTransferBeam(Vector3.atCenter(crystalPos), new Vector3(starPos), col, 0.18, 0.85F, 26);
        }
        addWave(new WaveRing(starPos.add(0, -0.05, 0), rgb, 0.22, 1.65, 0.16, 18, now, 0.82F));
    }

    private static void playFiveStarStart(ClientLevel level, int entityId, Vec3 startPos, List<BlockPos> crystals, long now) {
        if (SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START)
                    .pos(new Vector3(startPos))
                    .volume(0.85F)
                    .pitch(0.95F)
                    .play();
        }

        Entity raw = level.getEntity(entityId);
        float baseTime = raw != null ? raw.tickCount : 0F;
        int count = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();

        for (int i = 0; i < count; i++) {
            BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
            int rgb = cst.getConstellationColor().brighter().getColor() & 0xFFFFFF;
            addRibbon(new SpiralRibbon(entityId, startPos, i, count, rgb, baseTime,
                    now, DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK, true));
        }
        ClientLevel originLevel = level;
        int[] beamWaves = {0, 65, 130};
        for (int waveDelay : beamWaves) {
            Runnable fireWave = () -> {
                if (currentLevel == null || currentLevel != originLevel) return;
                Entity entity = currentLevel.getEntity(entityId);
                Vec3 target = entity != null ? entity.position().add(0, 0.38, 0) : startPos.add(0, 1.0, 0);
                for (int i = 0; i < Math.min(count, crystals.size()); i++) {
                    BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
                    spawnTransferBeam(Vector3.atCenter(crystals.get(i)), new Vector3(target),
                            cst.getConstellationColor().brighter(), 0.20, 0.76F, 72);
                }
            };
            if (waveDelay == 0) {
                fireWave.run();
            } else {
                ClientProxy.scheduleEffectTask(waveDelay, fireWave);
            }
        }

        int[] pillarDelays = {144, 176, 208};
        double[] pillarWidths = {0.28, 0.52, 0.86};
        for (int k = 0; k < pillarDelays.length; k++) {
            double width = pillarWidths[k];
            ColorWrapper pillarCol = k == 2 ? PURE_WHITE : (k == 1 ? WARM_GOLD : ICE_WHITE);
            ClientProxy.scheduleEffectTask(pillarDelays[k], () -> {
                if (currentLevel == null || currentLevel != originLevel) return;
                Entity entity = currentLevel.getEntity(entityId);
                Vec3 apex = entity != null ? entity.position().add(0, 0.35, 0) : startPos.add(0, 1.40, 0);
                spawnTransferBeam(new Vector3(apex.add(0, 36.0, 0)), new Vector3(apex), pillarCol, width, 0.78F, 48);
            });
        }
    }

    private static void playFiveStarBurst(Vec3 pos, long now, RandomSource rand) {
        if (SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH)
                    .pos(new Vector3(pos))
                    .volume(1.0F)
                    .pitch(1.08F)
                    .play();
        }

        addWave(new WaveRing(pos.add(0, -0.20, 0), 0xEAF6FF, 0.45, 5.50, 0.32, 34, now, 0.96F));
        addWave(new WaveRing(pos.add(0, -0.12, 0), 0xF5DC86, 0.25, 3.25, 0.24, 28, now, 0.92F));

        Vector3 origin = new Vector3(pos);
        for (int i = 0; i < 5; i++) {
            double ang = (i / 5.0) * Math.TAU + rand.nextDouble() * 0.4;
            double dist = 2.6 + rand.nextDouble() * 2.2;
            Vector3 target = origin.copy().add(Math.cos(ang) * dist, 0.4 + rand.nextDouble() * 2.4, Math.sin(ang) * dist);
            ColorWrapper arcCol = i % 2 == 0 ? WARM_GOLD : ICE_WHITE;
            EffectHelper.of(EffectTemplatesAS.LIGHTNING)
                    .spawn(origin.copy())
                    .makeDefault(target)
                    .setBuildTime(2)
                    .setAlpha(0.72F)
                    .color(FXColorFunction.constant(arcCol))
                    .persistence(FXPersistenceFunction.ALWAYS_PERSIST);
        }

        for (int i = 0; i < 56; i++) {
            Vector3 dir = Vector3.random(rand).normalize().multiply(0.04 + rand.nextDouble() * 0.11);
            dir.setY(Math.abs(dir.getY()) * 0.75 + 0.02);
            ColorWrapper color = i % 3 == 0 ? WARM_GOLD : (i % 3 == 1 ? PURE_WHITE : ICE_WHITE);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(origin.copy())
                    .setScale(0.18F + rand.nextFloat() * 0.18F)
                    .setAlpha(0.92F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, 0.0014, 0))
                    .setMaxAge(28 + rand.nextInt(24));
        }
    }

    private static void spawnTransferBeam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        StarlightVfxUtil.spawnTransferBeam(from, to, width, width, color, alpha, lifetime, FXAlphaFunction.FADE_OUT);
    }

    private static void spawnTwinHelix(Vec3 center, ColorWrapper colorA, ColorWrapper colorB,
                                       int motes, double baseRadius, double heightSpan, int duration, RandomSource rand) {
        double startPhase = rand.nextDouble() * Math.TAU;
        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angle0 = startPhase + (strandA ? 0.0 : Math.PI) + i * 0.52;
            double y0 = -0.30 + (i / (double) motes) * 0.35;
            double r0 = baseRadius + (rand.nextDouble() - 0.5) * 0.12;
            double angVel = (strandA ? 1.0 : -1.0) * (3.6 + rand.nextDouble() * 0.8);
            int maxAge = duration + rand.nextInt(5);

            Vec3 spawnPos = center.add(Math.cos(angle0) * r0, y0, Math.sin(angle0) * r0);
            VFXFacingParticle mote = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH).spawn(new Vector3(spawnPos));
            mote.position((fx, p, motion) -> {
                float prog = Mth.clamp(fx.getAge() / (float) maxAge, 0F, 1F);
                double ease = 1.0 - (1.0 - prog) * (1.0 - prog);
                double ang = angle0 + angVel * ease;
                double rad = r0 * (1.0 - 0.65 * prog);
                double y = y0 + heightSpan * ease;
                return new Vector3(center.x + Math.cos(ang) * rad, center.y + y, center.z + Math.sin(ang) * rad);
            });
            ColorWrapper color = i % 5 == 0 ? PURE_WHITE : (strandA ? colorA : colorB);
            mote.setScale(0.09F + rand.nextFloat() * 0.06F)
                    .setAlpha(0.88F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    private record WaveRing(Vec3 center, int rgb, double startRadius, double endRadius,
                            double crestHeight, int duration, long startTick, float peakAlpha) {}

    private record SpiralRibbon(int entityId, Vec3 fallbackOrigin, int index, int count, int rgb,
                                float baseTime, long startTick, int duration, boolean fiveStar) {}
}
