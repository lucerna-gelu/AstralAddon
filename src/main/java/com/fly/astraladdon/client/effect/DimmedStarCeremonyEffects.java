package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.DimmedStarEntityRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.network.DimmedStarEffectPacket;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.ClientProxy;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXPersistenceFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.sound.PlayableSoundInstance;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Astral-Sorcery-native choreography renderer for all Dimmed Star awakening events
 * (14-Lumen Convergence & 5-Constellation Guiding Star Awakening):
 * - Smooth geometric expanding starlight waves (zero pixel particles!)
 * - Silk-smooth spiraling {@link StarRainTrail} colored ribbon vortices
 * - Native {@link EffectTemplatesAS#LIGHT_BEAM_TRANSFER} beams & escalating sky pillars
 * - Native {@link EffectTemplatesAS#LIGHTNING} delicate celestial arcs & soft {@link EffectTemplatesAS#GENERIC_PARTICLE} motes
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class DimmedStarCeremonyEffects {
    private static final int WAVE_SEGMENTS = 64;
    private static final Vec3[] WAVE_DIRS = new Vec3[WAVE_SEGMENTS];
    private static final ColorWrapper ICE_WHITE = ColorWrapper.of(220, 244, 255);
    private static final ColorWrapper WARM_GOLD = ColorWrapper.of(246, 220, 146);
    private static final ColorWrapper PURE_WHITE = ColorWrapper.of(255, 253, 248);

    private static final RenderType GEOMETRY = RenderType.create(
            AstralAddon.key("dimmed_star_ceremony_geometry").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final int MAX_WAVES = 64;
    private static final int MAX_RIBBONS = 64;
    private static final List<WaveRing> WAVES = new ArrayList<>();
    private static final List<SpiralRibbon> RIBBONS = new ArrayList<>();
    private static ClientLevel currentLevel;

    private static void addWave(WaveRing wave) {
        if (WAVES.size() >= MAX_WAVES) WAVES.removeFirst();
        WAVES.add(wave);
    }

    private static void addRibbon(SpiralRibbon ribbon) {
        if (RIBBONS.size() >= MAX_RIBBONS) RIBBONS.removeFirst();
        RIBBONS.add(ribbon);
    }

    static {
        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            double ang = (i / (double) WAVE_SEGMENTS) * Math.TAU;
            WAVE_DIRS[i] = new Vec3(Math.cos(ang), 0.0, Math.sin(ang));
        }
    }

    private DimmedStarCeremonyEffects() {}

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(GEOMETRY);
    }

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
        RandomSource rng = level.random;
        Vec3 pos = new Vec3(pkt.x(), pkt.y(), pkt.z());

        switch (pkt.kind()) {
            case DimmedStarEffectPacket.KIND_ARTIFACT_AWAKEN -> playArtifactAwaken(pos, rng);
            case DimmedStarEffectPacket.KIND_LUMEN_PULSE -> playLumenPulse(level, pkt.entityId(), pos, pkt.index(), pkt.flag(), now);
            case DimmedStarEffectPacket.KIND_LUMEN_MERGE_START -> playLumenMergeStart(level, pkt.entityId(), pos, now, rng);
            case DimmedStarEffectPacket.KIND_LUMEN_MERGE_BURST -> playLumenMergeBurst(pos, now, rng);
            case DimmedStarEffectPacket.KIND_CONSTELLATION_CALL -> playConstellationCall(pkt.points(), pos, pkt.index(), now);
            case DimmedStarEffectPacket.KIND_FIVE_STAR_START -> playFiveStarStart(level, pkt.entityId(), pos, pkt.points(), now);
            case DimmedStarEffectPacket.KIND_FIVE_STAR_BURST -> playFiveStarBurst(pos, now, rng);
        }
    }

    private static void playArtifactAwaken(Vec3 playerPos, RandomSource rng) {
        Vec3 center = playerPos.add(0, 0.9, 0);
        spawnTwinHelix(center, ICE_WHITE, WARM_GOLD, 16, 0.72, 1.45, 22, rng);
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

    private static void playLumenMergeStart(ClientLevel level, int entityId, Vec3 startPos, long now, RandomSource rng) {
        if (com.fly.astraladdon.common.lib.SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START)
                    .pos(new Vector3(startPos))
                    .volume(0.75F)
                    .pitch(1.08F)
                    .play();
        }

        Entity raw = level.getEntity(entityId);
        float baseTime = raw != null ? raw.tickCount : 0F;
        long clientTick = ClientProxy.getClientTick();
        int n = GuidingStarItem.REQUIRED_LUMENS.size();
        for (int i = 0; i < n; i++) {
            int rgb = GuidingStarItem.REQUIRED_LUMENS.get(i).get().getColor(clientTick).getColor() & 0xFFFFFF;
            addRibbon(new SpiralRibbon(entityId, startPos, i, n, rgb, baseTime,
                    now, DimmedStarItemEntity.LUMEN_MERGE_TRANSMUTE_TICK, false));
        }

        // Twin-helix luminous buildup right before the Stage 2 bloom
        final ClientLevel originLevel = level;
        ClientProxy.scheduleEffectTask(132, () -> {
            if (currentLevel == null || currentLevel != originLevel) return;
            Entity e = currentLevel.getEntity(entityId);
            Vec3 center = e != null ? e.position().add(0, 0.35, 0) : startPos.add(0, 0.75, 0);
            spawnTwinHelix(center, ICE_WHITE, WARM_GOLD, 24, 0.68, 1.35, 48, rng);
        });
    }

    private static void playLumenMergeBurst(Vec3 pos, long now, RandomSource rng) {
        if (com.fly.astraladdon.common.lib.SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH)
                    .pos(new Vector3(pos))
                    .volume(0.90F)
                    .pitch(1.18F)
                    .play();
        }

        // Smooth geometric ice-blue expanding starlight wave
        addWave(new WaveRing(pos.add(0, -0.15, 0), 0xA8DCFF, 0.35, 3.85, 0.24, 28, now, 0.92F));
        addWave(new WaveRing(pos.add(0, -0.10, 0), 0xF0FAFF, 0.20, 2.20, 0.18, 20, now, 0.78F));

        // Crisp 14-block translucent ice-blue Astral starlight spire
        spawnTransferBeam(new Vector3(pos.add(0, -0.4, 0)), new Vector3(pos.add(0, 14.0, 0)), ICE_WHITE, 0.34, 0.76F, 40);

        // Soft drifting Astral native motes
        for (int i = 0; i < 38; i++) {
            Vector3 dir = Vector3.random(rng).normalize().multiply(0.035 + rng.nextDouble() * 0.085);
            dir.setY(Math.abs(dir.getY()) * 0.7 + 0.015);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(pos))
                    .setScale(0.16F + rng.nextFloat() * 0.14F)
                    .setAlpha(0.88F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? WARM_GOLD : (i % 2 == 0 ? PURE_WHITE : ICE_WHITE)))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, 0.0012, 0))
                    .setMaxAge(24 + rng.nextInt(18));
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
        if (com.fly.astraladdon.common.lib.SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START)
                    .pos(new Vector3(startPos))
                    .volume(0.85F)
                    .pitch(0.95F)
                    .play();
        }

        Entity raw = level.getEntity(entityId);
        float baseTime = raw != null ? raw.tickCount : 0F;
        int n = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();

        // 1. Launch 5 colored StarRainTrail constellation ribbons & 3 sustained waves of 5 Focus-Crystal beams
        for (int i = 0; i < n; i++) {
            BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
            int rgb = cst.getConstellationColor().brighter().getColor() & 0xFFFFFF;
            addRibbon(new SpiralRibbon(entityId, startPos, i, n, rgb, baseTime,
                    now, DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK, true));
        }
        final ClientLevel originLevel = level;
        int[] beamWaves = {0, 65, 130};
        for (int waveDelay : beamWaves) {
            Runnable fireWave = () -> {
                if (currentLevel == null || currentLevel != originLevel) return;
                Entity e = currentLevel.getEntity(entityId);
                Vec3 target = e != null ? e.position().add(0, 0.38, 0) : startPos.add(0, 1.0, 0);
                for (int i = 0; i < Math.min(n, crystals.size()); i++) {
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

        // 2. Three escalating white-gold celestial sky pillars descending from zenith
        int[] pillarDelays = {144, 176, 208};
        double[] pillarWidths = {0.28, 0.52, 0.86};
        for (int k = 0; k < pillarDelays.length; k++) {
            double width = pillarWidths[k];
            ColorWrapper pillarCol = k == 2 ? PURE_WHITE : (k == 1 ? WARM_GOLD : ICE_WHITE);
            ClientProxy.scheduleEffectTask(pillarDelays[k], () -> {
                if (currentLevel == null || currentLevel != originLevel) return;
                Entity e = currentLevel.getEntity(entityId);
                Vec3 apex = e != null ? e.position().add(0, 0.35, 0) : startPos.add(0, 1.40, 0);
                spawnTransferBeam(new Vector3(apex.add(0, 36.0, 0)), new Vector3(apex), pillarCol, width, 0.78F, 48);
            });
        }
    }

    private static void playFiveStarBurst(Vec3 pos, long now, RandomSource rng) {
        if (com.fly.astraladdon.common.lib.SoundsAA.isClientEnabled()) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH)
                    .pos(new Vector3(pos))
                    .volume(1.0F)
                    .pitch(1.08F)
                    .play();
        }

        // Dual smooth geometric starlight shockwaves: outer ice-white (5.5) + inner champagne-gold (3.2)
        addWave(new WaveRing(pos.add(0, -0.20, 0), 0xEAF6FF, 0.45, 5.50, 0.32, 34, now, 0.96F));
        addWave(new WaveRing(pos.add(0, -0.12, 0), 0xF5DC86, 0.25, 3.25, 0.24, 28, now, 0.92F));

        // Delicate Astral native celestial lightning arcs (inspired by ShootingStarExplosion)
        Vector3 origin = new Vector3(pos);
        for (int i = 0; i < 5; i++) {
            double ang = (i / 5.0) * Math.TAU + rng.nextDouble() * 0.4;
            double dist = 2.6 + rng.nextDouble() * 2.2;
            Vector3 target = origin.copy().add(Math.cos(ang) * dist, 0.4 + rng.nextDouble() * 2.4, Math.sin(ang) * dist);
            ColorWrapper arcCol = i % 2 == 0 ? WARM_GOLD : ICE_WHITE;
            EffectHelper.of(EffectTemplatesAS.LIGHTNING)
                    .spawn(origin.copy())
                    .makeDefault(target)
                    .setBuildTime(2)
                    .setAlpha(0.72F)
                    .color(FXColorFunction.constant(arcCol))
                    .persistence(FXPersistenceFunction.ALWAYS_PERSIST);
        }

        // Luminous drifting white-gold Astral stardust mist
        for (int i = 0; i < 56; i++) {
            Vector3 dir = Vector3.random(rng).normalize().multiply(0.04 + rng.nextDouble() * 0.11);
            dir.setY(Math.abs(dir.getY()) * 0.75 + 0.02);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(origin.copy())
                    .setScale(0.18F + rng.nextFloat() * 0.18F)
                    .setAlpha(0.92F)
                    .color(FXColorFunction.constant(i % 3 == 0 ? WARM_GOLD : (i % 3 == 1 ? PURE_WHITE : ICE_WHITE)))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, 0.0014, 0))
                    .setMaxAge(28 + rng.nextInt(24));
        }
    }

    private static void spawnTransferBeam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(from)
                .setup(to, width, width)
                .color(FXColorFunction.constant(color))
                .setAlpha(alpha)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(lifetime);
    }

    private static void spawnTwinHelix(Vec3 center, ColorWrapper colorA, ColorWrapper colorB,
                                       int motes, double baseRadius, double heightSpan, int duration, RandomSource rng) {
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        double startPhase = rng.nextDouble() * Math.TAU;
        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angle0 = startPhase + (strandA ? 0.0 : Math.PI) + i * 0.52;
            double y0 = -0.30 + (i / (double) motes) * 0.35;
            double r0 = baseRadius + (rng.nextDouble() - 0.5) * 0.12;
            double angVel = (strandA ? 1.0 : -1.0) * (3.6 + rng.nextDouble() * 0.8);
            int maxAge = duration + rng.nextInt(5);

            Vec3 spawnPos = center.add(Math.cos(angle0) * r0, y0, Math.sin(angle0) * r0);
            var mote = particles.spawn(new Vector3(spawnPos));
            mote.position((fx, p, motion) -> {
                float t = Mth.clamp(fx.getAge() / (float) maxAge, 0F, 1F);
                double ease = 1.0 - (1.0 - t) * (1.0 - t);
                double ang = angle0 + angVel * ease;
                double r = r0 * (1.0 - 0.65 * t);
                double y = y0 + heightSpan * ease;
                return new Vector3(center.x + Math.cos(ang) * r, center.y + y, center.z + Math.sin(ang) * r);
            });
            mote.setScale(0.09F + rng.nextFloat() * 0.06F)
                    .setAlpha(0.88F)
                    .color(FXColorFunction.constant(i % 5 == 0 ? PURE_WHITE : (strandA ? colorA : colorB)))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (currentLevel != mc.level) {
            clear();
            currentLevel = mc.level;
        }
        if (currentLevel == null || mc.isPaused()) return;
        long now = currentLevel.getGameTime();

        WAVES.removeIf(w -> now - w.startTick >= w.duration);
        RIBBONS.removeIf(r -> now - r.startTick > r.duration + 26);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (currentLevel == null || (WAVES.isEmpty() && RIBBONS.isEmpty())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != currentLevel) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = currentLevel.getGameTime();

        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(GEOMETRY);

        // 1. Smooth geometric expanding starlight waves
        for (WaveRing wave : WAVES) {
            float age = (now - wave.startTick) + partial;
            if (age < 0F || age >= wave.duration) continue;
            float t = Mth.clamp(age / (float) wave.duration, 0F, 1F);
            float expand = 1F - (1F - t) * (1F - t);
            float fade = (1F - t) * (1F - t) * wave.peakAlpha;
            double radius = Mth.lerp(expand, wave.startRadius, wave.endRadius);
            double inner = Math.max(0.05, radius - Math.min(0.85, wave.endRadius * 0.24));
            double outer = radius + Math.min(0.32, wave.endRadius * 0.10);

            Vec3 rel = wave.center.subtract(camPos);
            float r = ((wave.rgb >> 16) & 0xFF) / 255F;
            float g = ((wave.rgb >> 8) & 0xFF) / 255F;
            float b = (wave.rgb & 0xFF) / 255F;

            for (int i = 0; i < WAVE_SEGMENTS; i++) {
                Vec3 d0 = WAVE_DIRS[i];
                Vec3 d1 = WAVE_DIRS[(i + 1) % WAVE_SEGMENTS];
                waveStrip(vc, rel, d0, d1, inner, 0.04, 0F, radius, wave.crestHeight, fade, r, g, b);
                waveStrip(vc, rel, d0, d1, radius, wave.crestHeight, fade, outer, 0.06, 0F, r, g, b);
            }
        }

        // 2. Seamless 48-sample analytical StarRainTrail ribbons with shared vertex normals (zero gaps, zero kinks!)
        final int samples = 48;
        final float trailSpanTicks = 26.0F;
        for (SpiralRibbon ribbon : RIBBONS) {
            Entity e = currentLevel.getEntity(ribbon.entityId);
            float rawHeadAge;
            float baseTime = ribbon.baseTime;
            if (e instanceof DimmedStarItemEntity star && star.getCeremonyKind() != DimmedStarItemEntity.CEREMONY_NONE) {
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

            Vec3 liveCenter = e != null
                    ? e.getPosition(partial).add(0, 0.42, 0)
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
                float sAge = Mth.lerp(k / (float) samples, tailAge, headAge);
                float progress = Mth.clamp(sAge / (float) ribbon.duration, 0F, 1F);
                float liftU = Mth.clamp(sAge / liftEnd, 0F, 1F);
                float liftEase = liftU * liftU * (3F - 2F * liftU);
                double sy = startY + liftSpan * liftEase;
                float[] off = ribbon.fiveStar
                        ? DimmedStarEntityRenderer.constellationOrbitOffset(ribbon.index, ribbon.count, baseTime + sAge, progress)
                        : DimmedStarEntityRenderer.lumenOrbitOffset(ribbon.index, ribbon.count, baseTime + sAge, progress);
                pts[k] = new Vec3(baseX + off[0], sy + off[1], baseZ + off[2]).subtract(camPos);
            }

            // Compute one continuous shared side vector per vertex so adjacent quads share exact corner vertices!
            float baseWidth = ribbon.fiveStar ? 0.072F : 0.044F;
            Vec3[] sides = new Vec3[samples + 1];
            float[] alphas = new float[samples + 1];
            Vec3 prevSide = null;
            for (int k = 0; k <= samples; k++) {
                Vec3 prevP = pts[Math.max(0, k - 1)];
                Vec3 nextP = pts[Math.min(samples, k + 1)];
                Vec3 tangent = nextP.subtract(prevP);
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
                // Smooth tapered teardrop width & alpha (0 at tail -> full near head -> softly rounded tip)
                float headTaper = u > 0.92F ? 1F - ((u - 0.92F) / 0.08F) * 0.35F : 1F;
                float widthFactor = Mth.sqrt(u) * headTaper;
                sides[k] = side.scale(baseWidth * widthFactor);
                alphas[k] = u * u * 0.80F * endFade;
            }

            for (int k = 0; k < samples; k++) {
                StarRainTrail.strip(vc, pts[k + 1], pts[k], sides[k + 1], sides[k],
                        ribbon.rgb, alphas[k + 1], alphas[k]);
                StarRainTrail.strip(vc, pts[k + 1], pts[k], sides[k + 1].scale(0.36), sides[k].scale(0.36),
                        0xFFFFFF, alphas[k + 1] * 0.88F, alphas[k] * 0.88F);
            }
        }

        buffers.endBatch(GEOMETRY);
    }

    private static void waveStrip(VertexConsumer vc, Vec3 center, Vec3 d0, Vec3 d1,
                                  double rIn, double hIn, float aIn,
                                  double rOut, double hOut, float aOut,
                                  float r, float g, float b) {
        vc.addVertex((float) (center.x + d0.x * rIn), (float) (center.y + hIn), (float) (center.z + d0.z * rIn)).setColor(r, g, b, aIn);
        vc.addVertex((float) (center.x + d1.x * rIn), (float) (center.y + hIn), (float) (center.z + d1.z * rIn)).setColor(r, g, b, aIn);
        vc.addVertex((float) (center.x + d1.x * rOut), (float) (center.y + hOut), (float) (center.z + d1.z * rOut)).setColor(r, g, b, aOut);
        vc.addVertex((float) (center.x + d0.x * rOut), (float) (center.y + hOut), (float) (center.z + d0.z * rOut)).setColor(r, g, b, aOut);
    }

    private record WaveRing(Vec3 center, int rgb, double startRadius, double endRadius,
                            double crestHeight, int duration, long startTick, float peakAlpha) {}

    private record SpiralRibbon(int entityId, Vec3 fallbackOrigin, int index, int count, int rgb,
                                float baseTime, long startTick, int duration, boolean fiveStar) {}
}
