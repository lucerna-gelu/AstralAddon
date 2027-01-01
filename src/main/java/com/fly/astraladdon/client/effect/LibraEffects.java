package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.event.handler.LibraInputHandler;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.EntityTexturePalette;
import com.fly.astraladdon.client.render.LibraItemRenderer;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.libra.LibraDebt;
import com.fly.astraladdon.common.visual.LibraEffect;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LibraEffects {

    private static final RenderType STAR_LINE = RenderTypesAA.STAR_LINE_DEPTH;
    private static final RenderType STAR_LINE_XRAY = RenderTypesAA.STAR_LINE_XRAY;
    private static final RenderType STARS_DEPTH = RenderTypesAA.TRIANGLES_DEPTH;
    private static final RenderType STARS_XRAY = RenderTypesAA.TRIANGLES_XRAY;
    private static final RenderType RIBBONS_XRAY = RenderTypesAA.QUADS_XRAY;

    private static final int MAX_VISUAL_QUEUE = 64;
    private static final List<JudgmentVisual> JUDGMENTS = new ArrayList<>();
    private static final List<EquinoxCutVisual> CUTS = new ArrayList<>();
    private static final List<WeighSurgeVisual> WEIGH_SURGES = new ArrayList<>();
    private static final List<KarmaAscentVisual> KARMA_ASCENTS = new ArrayList<>();
    private static final List<DiskRippleVisual> DISK_RIPPLES = new ArrayList<>();
    private static final List<InnocentVisual> INNOCENTS = new ArrayList<>();
    private static final List<Integer> CACHED_DEBTOR_IDS = new ArrayList<>();
    private static final Map<Integer, GrandCanopyVisual> REMOTE_CANOPIES = new HashMap<>();
    private static final Map<Integer, Integer> LINKED_OUTLINES = new HashMap<>();
    private static final Map<Integer, Long> REMOTE_LEFT_CAST_TICK = new HashMap<>();
    private static final Map<Integer, Long> REMOTE_VERDICT_TICK = new HashMap<>();

    private static ClientLevel effectLevel;
    private static float prevCanopyVis;
    private static float canopyVis;
    private static float prevDiskHeight = (float) LibraSkyRenderer.BASE_CANOPY_HEIGHT;
    private static float diskHeight = (float) LibraSkyRenderer.BASE_CANOPY_HEIGHT;
    private static double diskSpin;
    private static double prevDiskSpin;
    private static long localVerdictTick = -1000L;
    private static int localVerdictDuration = 28;
    private static long localSinglePulseTick = -1000L;

    public static boolean isLinkedEntity(Entity entity) {
        return effectLevel != null
                && !LINKED_OUTLINES.isEmpty()
                && entity.level() == effectLevel
                && entity instanceof LivingEntity living
                && living.isAlive()
                && LINKED_OUTLINES.containsKey(entity.getId());
    }

    public static int linkedOutlineColor(Entity entity) {
        return LINKED_OUTLINES.getOrDefault(entity.getId(), LibraSkyRenderer.COLOR_LIBRA_THEME);
    }

    public static float remoteLeftCastAge(int ownerId, long now, float partial) {
        Long tick = REMOTE_LEFT_CAST_TICK.get(ownerId);
        if (tick == null) return LibraInputHandler.LEFT_CAST_TICKS;
        float age = now - tick + partial;
        return age < 0F || age >= LibraInputHandler.LEFT_CAST_TICKS ? LibraInputHandler.LEFT_CAST_TICKS : age;
    }

    public static float remoteVerdictAge(int ownerId, long now, float partial) {
        Long tick = REMOTE_VERDICT_TICK.get(ownerId);
        if (tick == null) return LibraInputHandler.VERDICT_KICK_TICKS;
        float age = now - tick + partial;
        return age < 0F || age >= LibraInputHandler.VERDICT_KICK_TICKS ? LibraInputHandler.VERDICT_KICK_TICKS : age;
    }

    public static void clear() {
        useLevel(null);
        EntityTexturePalette.clear();
    }

    public static void handle(LibraEffect effect) {
        Minecraft client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;
        long now = effectLevel.getGameTime();
        boolean isLocal = client.player != null && client.player.getId() == effect.ownerId();

        switch (effect.kind()) {
            case WEIGH -> {
                if (isLocal && client.player != null) {
                    LibraInputHandler.onWeighImpulse(effect.ratio());
                    if (effect.targetId() >= 0) {
                        int mobColor = resolveEntityStarColor(effect.targetId());
                        LINKED_OUTLINES.put(effect.targetId(), mobColor);
                        RandomSource rng = effectLevel.random;
                        double launchAngle = rng.nextDouble() * Math.TAU;
                        double launchRadius = 2.4 + rng.nextDouble() * 3.0;
                        double launchLift = -1.2 + rng.nextDouble() * 4.4;
                        float ctrlBias = 0.24F + rng.nextFloat() * 0.34F;
                        int duration = 12 + rng.nextInt(6);
                        addCapped(WEIGH_SURGES, new WeighSurgeVisual(effect.targetId(), effect.anchor(),
                                effect.ratio(), mobColor, now, duration,
                                launchAngle, launchRadius, launchLift, ctrlBias));
                    }
                }
            }
            case INNOCENT -> addCapped(INNOCENTS, new InnocentVisual(effect.targetId(), effect.anchor(), now,
                    Math.max(8, effect.duration())));
            case SINGLE_CAST, AFTERLIFE_CAST -> {
                if (effect.kind() == LibraEffect.Kind.SINGLE_CAST) {
                    if (isLocal) {
                        LibraInputHandler.onLeftCastAnim();
                    } else {
                        REMOTE_LEFT_CAST_TICK.put(effect.ownerId(), now);
                    }
                }
                int delay = Math.max(4, effect.duration());
                int mobColor = resolveEntityStarColor(effect.targetId());
                if (effect.targetId() >= 0) {
                    LINKED_OUTLINES.put(effect.targetId(), mobColor);
                }
                if (isLocal && client.player != null) {
                    localSinglePulseTick = now;
                    Vec3 pos = resolveEntityCenter(effect.targetId(), effect.anchor());
                    Vec3 playerPos = client.player.position();
                    Vec3 mapped = LibraSkyRenderer.projectOffsetToDisk(pos.x - playerPos.x, pos.z - playerPos.z);
                    addCapped(DISK_RIPPLES, new DiskRippleVisual(mapped.x, mapped.z, now, 12, mobColor, 2.2));
                }
                addCapped(JUDGMENTS, new JudgmentVisual(effect.targetId(), effect.anchor(),
                        effect.ratio(), mobColor, now, delay));
            }
            case EQUINOX_CUT -> {
                Vec3 pos = resolveEntityCenter(effect.targetId(), effect.anchor());
                double scale = resolveEntityScale(effect.targetId());
                int mobColor = resolveEntityStarColor(effect.targetId());
                addCapped(CUTS, new EquinoxCutVisual(effect.targetId(), pos, effect.ratio(), mobColor, scale, now));
                if (isLocal && client.player != null) {
                    Vec3 playerPos = client.player.position();
                    Vec3 mapped = LibraSkyRenderer.projectOffsetToDisk(pos.x - playerPos.x, pos.z - playerPos.z);
                    addCapped(DISK_RIPPLES, new DiskRippleVisual(mapped.x, mapped.z, now, 14, mobColor, 1.9));
                }
                LibraJudgmentRenderer.spawnCutSparks(effectLevel, pos, scale, mobColor);
            }
            case KARMA_SEED -> {
                int mobColor = resolveEntityStarColor(effect.targetId());
                RandomSource rng = effectLevel.random;
                double launchAngle = rng.nextDouble() * Math.TAU;
                double launchRadius = 2.0 + rng.nextDouble() * 2.8;
                double launchLift = 0.4 + rng.nextDouble() * 3.0;
                float ctrlBias = 0.30F + rng.nextFloat() * 0.30F;
                addCapped(KARMA_ASCENTS, new KarmaAscentVisual(effect.ownerId(), effect.anchor(), mobColor,
                        now, 17 + rng.nextInt(5), launchAngle, launchRadius, launchLift, ctrlBias));
            }
            case GRAND_CHARGE -> {
                if (!isLocal) {
                    GrandCanopyVisual canopy = REMOTE_CANOPIES.computeIfAbsent(effect.ownerId(),
                            id -> new GrandCanopyVisual(id, effect.anchor(), now));
                    canopy.anchor = effect.anchor();
                    canopy.linkedIds = effect.linkedIds();
                    canopy.lastSyncTick = now;
                    canopy.verdictTick = -1L;
                }
            }
            case GRAND_END -> REMOTE_CANOPIES.remove(effect.ownerId());
            case GRAND_VERDICT -> {
                if (isLocal) {
                    LibraInputHandler.onGrandVerdictAnim();
                    localVerdictTick = now;
                    localVerdictDuration = Math.max(20, effect.duration());
                    DISK_RIPPLES.add(new DiskRippleVisual(0.0, 0.0, now, 24, LibraSkyRenderer.COLOR_LIBRA_THEME, 5.8));
                } else {
                    REMOTE_VERDICT_TICK.put(effect.ownerId(), now);
                    GrandCanopyVisual canopy = REMOTE_CANOPIES.computeIfAbsent(effect.ownerId(),
                            id -> new GrandCanopyVisual(id, effect.anchor(), now));
                    canopy.anchor = effect.anchor();
                    canopy.linkedIds = effect.linkedIds();
                    canopy.verdictTick = now;
                    canopy.verdictDuration = Math.max(20, effect.duration());
                    canopy.lastSyncTick = now;
                }
            }
        }
    }

    public static void tick(ClientLevel activeLevel, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);
        LocalPlayer player = client.player;

        prevCanopyVis = canopyVis;
        boolean recording = player != null && player.isAlive() && !player.isSpectator()
                && LibraCombat.hasLibraInInventory(player) && LibraCombat.canUse(player);
        canopyVis = recording ? Math.min(1F, canopyVis + 1F / 16F) : Math.max(0F, canopyVis - 1F / 14F);

        float charge = LibraInputHandler.chargeProgress(1F);
        boolean inVerdict = now - localVerdictTick >= 0 && now - localVerdictTick < localVerdictDuration;
        float verdictHold = inVerdict ? Math.max(0F, 1F - (now - localVerdictTick) / (float) localVerdictDuration) : 0F;
        float press = Math.max(charge, verdictHold * 0.85F);

        prevDiskHeight = diskHeight;
        float targetHeight = (float) Mth.lerp(LibraSkyRenderer.easeInOutCubic(press),
                LibraSkyRenderer.BASE_CANOPY_HEIGHT, LibraSkyRenderer.CHARGE_CANOPY_HEIGHT);
        diskHeight = Mth.lerp(0.22F, diskHeight, targetHeight);

        prevDiskSpin = diskSpin;
        diskSpin += 0.0024 + charge * 0.024 + verdictHold * 0.010;

        JUDGMENTS.removeIf(judgment -> {
            judgment.updateAnchor();
            return now - judgment.startTick >= judgment.delay + 7;
        });
        CUTS.removeIf(cut -> {
            cut.updateAnchor();
            return now - cut.startTick >= EquinoxCutVisual.DURATION;
        });
        WEIGH_SURGES.removeIf(surge -> {
            surge.updateAnchor();
            long elapsed = now - surge.startTick;
            if (elapsed == surge.duration && player != null) {
                Vec3 mapped = LibraSkyRenderer.projectOffsetToDisk(surge.anchor.x - player.getX(), surge.anchor.z - player.getZ());
                DISK_RIPPLES.add(new DiskRippleVisual(mapped.x, mapped.z, now, 13, surge.mobColor, 1.4));
            }
            return elapsed >= surge.duration + 5;
        });
        KARMA_ASCENTS.removeIf(ascent -> now - ascent.startTick() >= ascent.duration() + 5);
        DISK_RIPPLES.removeIf(ripple -> now - ripple.startTick() >= ripple.duration());
        INNOCENTS.removeIf(innocent -> now - innocent.startTick() >= innocent.duration());
        REMOTE_CANOPIES.values().removeIf(canopy -> {
            if (canopy.verdictTick >= 0) {
                return now - canopy.verdictTick >= canopy.verdictDuration;
            }
            return now - canopy.lastSyncTick > 10;
        });
        REMOTE_LEFT_CAST_TICK.values().removeIf(tick -> now - tick > LibraInputHandler.LEFT_CAST_TICKS + 4);
        REMOTE_VERDICT_TICK.values().removeIf(tick -> now - tick > LibraInputHandler.VERDICT_KICK_TICKS + 4);
        LibraItemRenderer.tickEvokerPoses(effectLevel, now);

        LINKED_OUTLINES.clear();
        CACHED_DEBTOR_IDS.clear();
        if (recording && player != null) {
            LibraDebt debtState = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);
            if (debtState != null && !debtState.isEmpty()) {
                double scanRadius = LibraCombat.castRange();
                AABB scanBounds = player.getBoundingBox().inflate(scanRadius);
                double scanSqr = scanRadius * scanRadius;
                for (LivingEntity entity : effectLevel.getEntitiesOfClass(LivingEntity.class, scanBounds, candidate ->
                        candidate != player && candidate.isAlive() && !candidate.isSpectator())) {
                    if (entity.distanceToSqr(player) > scanSqr) continue;
                    if (unifiedDebt(debtState, entity) > 1.0E-5) {
                        CACHED_DEBTOR_IDS.add(entity.getId());
                        LINKED_OUTLINES.put(entity.getId(), EntityTexturePalette.starColorFor(entity));
                    }
                }
            }
        }
        for (JudgmentVisual judgment : JUDGMENTS) {
            Entity raw = effectLevel.getEntity(judgment.targetId);
            if (raw instanceof LivingEntity living && living.isAlive()) {
                LINKED_OUTLINES.putIfAbsent(judgment.targetId, judgment.mobColor);
            }
        }
        for (GrandCanopyVisual remote : REMOTE_CANOPIES.values()) {
            for (int id : remote.linkedIds) {
                Entity raw = effectLevel.getEntity(id);
                if (raw instanceof LivingEntity living && living.isAlive()) {
                    LINKED_OUTLINES.putIfAbsent(id, EntityTexturePalette.starColorFor(living));
                }
            }
        }
    }

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel activeLevel, float partial, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        for (Player player : effectLevel.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player == client.player && !camera.isDetached()) continue;
            if (player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA)) {
                LibraItemRenderer.renderWorldFloating(buffers, player, camPos, partial, now);
            }
        }

        float vis = Mth.lerp(partial, prevCanopyVis, canopyVis);
        boolean hasPersistent = vis > 0.01F && client.player != null;
        if (!hasPersistent && JUDGMENTS.isEmpty() && CUTS.isEmpty() && WEIGH_SURGES.isEmpty()
                && KARMA_ASCENTS.isEmpty() && INNOCENTS.isEmpty() && REMOTE_CANOPIES.isEmpty()) {
            return;
        }

        Vec3 camRight = new Vector3(1.0, 0.0, 0.0).rotate(camera.rotation()).toVector3d();
        Vec3 camUp = new Vector3(0.0, 1.0, 0.0).rotate(camera.rotation()).toVector3d();

        VertexConsumer starLines = buffers.getBuffer(STAR_LINE);
        VertexConsumer skyStars = buffers.getBuffer(STARS_DEPTH);
        VertexConsumer xrayLines = buffers.getBuffer(STAR_LINE_XRAY);
        VertexConsumer xrayStars = buffers.getBuffer(STARS_XRAY);
        VertexConsumer xrayRibbons = buffers.getBuffer(RIBBONS_XRAY);

        double currentDiskHeight = Mth.lerp(partial, prevDiskHeight, diskHeight);
        Vec3 localCanopyWorld = null;
        if (hasPersistent) {
            LocalPlayer player = client.player;
            Vec3 playerPos = player.getPosition(partial);
            localCanopyWorld = playerPos.add(0.0, currentDiskHeight, 0.0);
            renderLocalPersistentCanopy(starLines, skyStars, xrayRibbons, xrayStars, player, playerPos,
                    localCanopyWorld, camPos, camRight, camUp, vis, now, partial);
        }

        for (GrandCanopyVisual remote : REMOTE_CANOPIES.values()) {
            renderRemoteCanopy(starLines, skyStars, xrayRibbons, xrayStars, camPos, camRight, camUp, remote, now, partial);
        }

        for (WeighSurgeVisual surge : WEIGH_SURGES) {
            if (localCanopyWorld != null && client.player != null) {
                LibraJudgmentRenderer.renderWeighSurge(xrayRibbons, xrayStars, client.player.getPosition(partial),
                        localCanopyWorld, camPos, camRight, camUp, surge, now, partial);
            }
        }
        for (KarmaAscentVisual ascent : KARMA_ASCENTS) {
            LibraJudgmentRenderer.renderKarmaAscent(xrayRibbons, xrayStars, effectLevel, currentDiskHeight,
                    camPos, camRight, camUp, ascent, now, partial);
        }

        for (InnocentVisual innocent : INNOCENTS) {
            LibraJudgmentRenderer.renderInnocent(xrayStars, xrayLines, camPos, camRight, camUp, innocent, now, partial);
        }
        for (JudgmentVisual judgment : JUDGMENTS) {
            LibraJudgmentRenderer.renderJudgment(xrayStars, xrayRibbons, camPos, camRight, camUp, judgment, now, partial);
        }
        for (EquinoxCutVisual cut : CUTS) {
            LibraJudgmentRenderer.renderEquinoxCut(xrayStars, camPos, camRight, cut, now, partial);
        }

        buffers.endBatch(STAR_LINE);
        buffers.endBatch(STARS_DEPTH);
        buffers.endBatch(RIBBONS_XRAY);
        buffers.endBatch(STAR_LINE_XRAY);
        buffers.endBatch(STARS_XRAY);
    }

    static Vec3 resolveEntityCenter(int entityId, Vec3 fallback) {
        if (effectLevel != null && entityId >= 0) {
            Entity entity = effectLevel.getEntity(entityId);
            if (entity != null && entity.isAlive()) {
                return entity.getBoundingBox().getCenter();
            }
        }
        return fallback;
    }

    static Vec3 resolveInterpolatedCenter(int entityId, Vec3 fallback, float partial) {
        if (effectLevel != null && entityId >= 0) {
            Entity entity = effectLevel.getEntity(entityId);
            if (entity != null && entity.isAlive()) {
                return entity.getPosition(partial).add(0.0, entity.getBbHeight() * 0.5, 0.0);
            }
        }
        return fallback;
    }

    static double resolveEntityScale(int entityId) {
        if (effectLevel != null && entityId >= 0) {
            Entity entity = effectLevel.getEntity(entityId);
            if (entity != null) {
                return Mth.clamp(Math.max(entity.getBbWidth(), entity.getBbHeight() * 0.62), 0.9, 3.8);
            }
        }
        return 1.0;
    }

    private static <T> void addCapped(List<T> list, T element) {
        if (list.size() >= MAX_VISUAL_QUEUE) {
            list.removeFirst();
        }
        list.add(element);
    }

    private static void useLevel(ClientLevel current) {
        if (effectLevel != current) {
            effectLevel = current;
            prevCanopyVis = 0F;
            canopyVis = 0F;
            prevDiskHeight = (float) LibraSkyRenderer.BASE_CANOPY_HEIGHT;
            diskHeight = (float) LibraSkyRenderer.BASE_CANOPY_HEIGHT;
            prevDiskSpin = 0.0;
            diskSpin = 0.0;
            localVerdictTick = -1000L;
            localSinglePulseTick = -1000L;
            JUDGMENTS.clear();
            CUTS.clear();
            WEIGH_SURGES.clear();
            KARMA_ASCENTS.clear();
            DISK_RIPPLES.clear();
            CACHED_DEBTOR_IDS.clear();
            INNOCENTS.clear();
            REMOTE_CANOPIES.clear();
            LINKED_OUTLINES.clear();
            REMOTE_LEFT_CAST_TICK.clear();
            REMOTE_VERDICT_TICK.clear();
            LibraItemRenderer.clearPoseStates();
        }
    }

    private static void renderLocalPersistentCanopy(VertexConsumer starLines, VertexConsumer skyStars,
                                                    VertexConsumer xrayRibbons, VertexConsumer xrayStars,
                                                    LocalPlayer player, Vec3 playerPos, Vec3 canopyWorld,
                                                    Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                    float visibility, long now, float partial) {
        Vec3 canopyCenter = canopyWorld.subtract(camPos);
        LibraDebt debtState = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);

        float charge = LibraInputHandler.chargeProgress(partial);
        float verdictAge = now - localVerdictTick + partial;
        boolean inVerdict = verdictAge >= 0F && verdictAge < localVerdictDuration;
        float verdictProgress = inVerdict ? Mth.clamp(verdictAge / localVerdictDuration, 0F, 1F) : 0F;
        float verdictFlare = inVerdict ? (1F - verdictProgress) * (1F - verdictProgress) : 0F;

        float singleAge = now - localSinglePulseTick + partial;
        float singlePulse = singleAge >= 0F && singleAge < 14F
                ? (1F - singleAge / 14F) * (1F - singleAge / 14F)
                : 0F;

        double spin = Mth.lerp(partial, prevDiskSpin, diskSpin);
        Vec3 libraFulcrum = LibraSkyRenderer.libraFulcrumPos(canopyCenter, spin);
        float time = (now % 24000L) + partial;
        float alpha = LibraSkyRenderer.easeOutCubic(visibility);
        float activeBoost = Math.max(Math.max(charge, verdictFlare), singlePulse * 0.65F);

        LibraSkyRenderer.renderCelestialDiskGeometry(starLines, skyStars, canopyCenter, camRight, camUp,
                spin, time, alpha, activeBoost, charge, Math.max(verdictFlare, singlePulse * 0.70F));

        if (inVerdict) {
            double waveRadius = Mth.lerp(LibraSkyRenderer.easeOutCubic(verdictProgress), 0.8, LibraSkyRenderer.DISK_OUTER_RADIUS);
            LibraSkyRenderer.drawFeatheredDiskRing(starLines, canopyCenter, waveRadius, 0.56 * (1F - verdictProgress * 0.42F),
                    LibraSkyRenderer.COLOR_LIBRA_THEME, verdictFlare * 0.88F);
            LibraSkyRenderer.drawFeatheredDiskRing(starLines, canopyCenter, waveRadius * 0.985, 0.16 * (1F - verdictProgress * 0.45F),
                    LibraSkyRenderer.COLOR_MOON_WHITE, verdictFlare);
            if (verdictProgress > 0.42F) {
                float rimProgress = (verdictProgress - 0.42F) / 0.58F;
                float rimGlowAlpha = Mth.sin(rimProgress * Mth.PI) * 0.72F;
                LibraSkyRenderer.drawFeatheredDiskRing(starLines, canopyCenter, LibraSkyRenderer.DISK_OUTER_RADIUS,
                        0.48, LibraSkyRenderer.COLOR_MOON_WHITE, rimGlowAlpha);
            }
        }

        for (DiskRippleVisual ripple : DISK_RIPPLES) {
            float age = now - ripple.startTick() + partial;
            if (age < 0F || age >= ripple.duration()) continue;
            float progress = age / ripple.duration();
            float rippleAlpha = (1F - progress) * (1F - progress) * alpha * 0.65F;
            Vec3 rippleCenter = canopyCenter.add(ripple.offsetX(), 0.02, ripple.offsetZ());
            LibraSkyRenderer.drawFeatheredDiskRing(starLines, rippleCenter,
                    0.18 + LibraSkyRenderer.easeOutCubic(progress) * ripple.maxRadius(),
                    0.09 * (1F - progress * 0.45F), ripple.color(), rippleAlpha);
        }

        Map<Integer, JudgmentVisual> activeJudgments = new HashMap<>();
        for (JudgmentVisual judgment : JUDGMENTS) {
            activeJudgments.put(judgment.targetId, judgment);
        }

        boolean holdingLibra = player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA);
        int hoveredId = holdingLibra ? LibraInputHandler.hoveredTargetId() : -1;
        Set<Integer> renderedCordIds = new HashSet<>();

        if (debtState != null && !debtState.isEmpty() && !CACHED_DEBTOR_IDS.isEmpty()) {
            double castRange = LibraCombat.castRange();
            double scanSqr = castRange * castRange;

            for (int debtorId : CACHED_DEBTOR_IDS) {
                Entity raw = effectLevel.getEntity(debtorId);
                if (!(raw instanceof LivingEntity entity) || !entity.isAlive() || entity.isSpectator()) continue;
                double distSqr = entity.distanceToSqr(player);
                if (distSqr > scanSqr) continue;

                double debt = unifiedDebt(debtState, entity);
                if (debt <= 1.0E-5) continue;

                renderedCordIds.add(entity.getId());
                float ratio = (float) debt;
                boolean hovered = entity.getId() == hoveredId;
                boolean inGrandRange = distSqr <= scanSqr && debtState.entityDebt(entity.getUUID()) > 1.0E-5;
                int mobColor = EntityTexturePalette.starColorFor(entity);

                JudgmentVisual judgment = activeJudgments.get(entity.getId());
                float judgeProgress = computeJudgeDescent(judgment, now, partial);
                float judgeFlash = computeJudgeFlash(judgment, now, partial);
                float grandLock = inGrandRange ? Math.max(charge, verdictFlare) : 0F;
                float diskRayProgress = resolveDiskRayProgress(judgeFlash, inGrandRange, charge, verdictFlare);
                float diskRayAlpha = Math.max(grandLock, judgeFlash);

                float emphasis = Math.max(hovered ? 0.90F : 0F, Math.max(grandLock, judgeFlash));
                renderDebtorSkyLink(xrayRibbons, skyStars, xrayStars, playerPos, canopyCenter, libraFulcrum,
                        camPos, camRight, camUp, entity, mobColor, ratio, emphasis, alpha, time, partial, hovered,
                        diskRayProgress, diskRayAlpha, judgeProgress);
            }
        }

        for (JudgmentVisual judgment : JUDGMENTS) {
            if (renderedCordIds.contains(judgment.targetId)) continue;
            Entity raw = effectLevel.getEntity(judgment.targetId);
            if (!(raw instanceof LivingEntity entity) || !entity.isAlive()) continue;
            float age = now - judgment.startTick + partial;
            float fade = age > judgment.delay ? 1F - Mth.clamp((age - judgment.delay) / 7F, 0F, 1F) : 1F;
            if (fade <= 0.02F) continue;
            renderedCordIds.add(entity.getId());
            float judgeProgress = computeJudgeDescent(judgment, now, partial);
            float judgeFlash = computeJudgeFlash(judgment, now, partial);
            renderDebtorSkyLink(xrayRibbons, skyStars, xrayStars, playerPos, canopyCenter, libraFulcrum,
                    camPos, camRight, camUp, entity, judgment.mobColor, judgment.ratio, Math.max(0.85F, judgeFlash),
                    alpha * fade, time, partial, false, 1F, judgeFlash, judgeProgress);
        }
    }

    private static float resolveDiskRayProgress(float judgeFlash, boolean inGrandRange, float charge, float verdictFlare) {
        if (judgeFlash > 0F) return 1F;
        if (inGrandRange && charge > 0.02F) return LibraSkyRenderer.easeOutCubic(charge);
        if (inGrandRange && verdictFlare > 0.02F) return 1F;
        return 0F;
    }

    private static float computeJudgeDescent(JudgmentVisual judgment, long now, float partial) {
        if (judgment == null) return -1F;
        float age = now - judgment.startTick + partial;
        if (age < 0F || age > judgment.delay) return -1F;
        return Mth.clamp(age / Math.max(1F, judgment.delay), 0F, 1F);
    }

    private static float computeJudgeFlash(JudgmentVisual judgment, long now, float partial) {
        if (judgment == null) return 0F;
        float age = now - judgment.startTick + partial;
        if (age < 0F || age > judgment.delay + 7F) return 0F;
        if (age <= judgment.delay) {
            return 0.65F + 0.35F * Mth.clamp(age / Math.max(1F, judgment.delay), 0F, 1F);
        }
        return 1F - Mth.clamp((age - judgment.delay) / 7F, 0F, 1F);
    }

    private static void renderDebtorSkyLink(VertexConsumer xrayRibbons, VertexConsumer skyStars,
                                            VertexConsumer xrayStars,
                                            Vec3 playerPos, Vec3 canopyCenter, Vec3 libraFulcrum,
                                            Vec3 camPos, Vec3 camRight, Vec3 camUp, LivingEntity entity,
                                            int mobColor, float ratio, float emphasis,
                                            float alpha, float time, float partial, boolean hovered,
                                            float diskRayProgress, float diskRayAlpha, float judgeProgress) {
        Vec3 entityPos = entity.getPosition(partial);
        Vec3 entityAnchor = entityPos.add(0.0, entity.getBbHeight() + 0.38, 0.0).subtract(camPos);
        Vec3 diskOffset = LibraSkyRenderer.projectOffsetToDisk(entityPos.x - playerPos.x, entityPos.z - playerPos.z);
        Vec3 diskNode = canopyCenter.add(diskOffset.x, -0.02, diskOffset.z);

        if (diskRayProgress > 0.02F && diskRayAlpha > 0.02F) {
            int rayColor = FastColor.ARGB32.lerp(diskRayAlpha * 0.55F, mobColor, LibraSkyRenderer.COLOR_LIBRA_THEME);
            ConstellationRenderer.connection(skyStars, libraFulcrum, diskNode,
                    0.064 + diskRayAlpha * 0.032, rayColor, diskRayProgress,
                    alpha * diskRayAlpha * 0.78F, diskRayAlpha * 0.72F);
        }

        float normMag = Mth.clamp(ratio, 0F, 1F);
        float overMag = Mth.clamp(ratio - 1.0F, 0F, 1.0F);
        float shimmer = 0.88F + 0.12F * Mth.sin(time * (0.10F + normMag * 0.14F) + entity.getId() * 1.7F);

        float starAlpha = alpha * Mth.clamp(0.46F + normMag * 0.50F + emphasis * 0.30F, 0F, 1F) * shimmer;
        double starRadius = (0.068 + normMag * 0.088 + overMag * 0.048) * (1.0 + emphasis * 0.36);
        float starFlare = Mth.clamp(normMag * 0.78F + overMag * 0.25F + emphasis * 0.50F, 0F, 1F);
        ConstellationRenderer.star(skyStars, diskNode, camRight, camUp, starRadius, mobColor, starAlpha, starFlare);

        LibraSkyRenderer.drawStraightStarCord(xrayRibbons, xrayStars, diskNode, entityAnchor, camRight, camUp,
                mobColor, ratio, emphasis, alpha, judgeProgress);

        if (hovered) {
            LibraSkyRenderer.renderDebtorMiniAxis(xrayStars, entityAnchor, camRight, camUp, entity.getBbWidth(),
                    ratio, mobColor, alpha * 0.92F, time);
        }
    }

    private static void renderRemoteCanopy(VertexConsumer starLines, VertexConsumer skyStars,
                                           VertexConsumer xrayRibbons, VertexConsumer xrayStars,
                                           Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                           GrandCanopyVisual canopy, long now, float partial) {
        Entity owner = effectLevel.getEntity(canopy.ownerId);
        Vec3 ownerPos = owner != null ? owner.getPosition(partial) : canopy.anchor;
        boolean verdict = canopy.verdictTick >= 0;
        float progress;
        float alpha;
        float verdictFlare = 0F;
        if (!verdict) {
            float age = now - canopy.startTick + partial;
            progress = Mth.clamp(age / LibraCombat.GRAND_CHARGE_TICKS, 0F, 1F);
            alpha = LibraSkyRenderer.easeOutCubic(Mth.clamp(age / 5F, 0F, 1F)) * 0.92F;
        } else {
            float post = now - canopy.verdictTick + partial;
            float fadeProgress = Mth.clamp(post / canopy.verdictDuration, 0F, 1F);
            progress = 1F;
            alpha = (1F - fadeProgress) * (1F - fadeProgress);
            verdictFlare = alpha;
        }
        if (alpha <= 0.02F) return;

        double height = Mth.lerp(LibraSkyRenderer.easeInOutCubic(progress),
                LibraSkyRenderer.BASE_CANOPY_HEIGHT, LibraSkyRenderer.CHARGE_CANOPY_HEIGHT);
        Vec3 canopyCenter = ownerPos.add(0.0, height, 0.0).subtract(camPos);
        float time = (now % 24000L) + partial;
        double spin = time * 0.012;
        Vec3 libraFulcrum = LibraSkyRenderer.libraFulcrumPos(canopyCenter, spin);

        LibraSkyRenderer.renderCelestialDiskGeometry(starLines, skyStars, canopyCenter, camRight, camUp,
                spin, time, alpha, Math.max(progress, verdictFlare), verdict ? 0F : progress, verdictFlare);

        if (verdict) {
            float waveProgress = Mth.clamp((now - canopy.verdictTick + partial) / canopy.verdictDuration, 0F, 1F);
            double waveRadius = Mth.lerp(LibraSkyRenderer.easeOutCubic(waveProgress), 0.8, LibraSkyRenderer.DISK_OUTER_RADIUS);
            LibraSkyRenderer.drawFeatheredDiskRing(starLines, canopyCenter, waveRadius, 0.52 * (1F - waveProgress * 0.45F),
                    LibraSkyRenderer.COLOR_LIBRA_THEME, alpha * 0.85F);
            LibraSkyRenderer.drawFeatheredDiskRing(starLines, canopyCenter, waveRadius * 0.985, 0.15 * (1F - waveProgress * 0.45F),
                    LibraSkyRenderer.COLOR_MOON_WHITE, alpha);
        }

        for (int id : canopy.linkedIds) {
            Entity debtor = effectLevel.getEntity(id);
            if (!(debtor instanceof LivingEntity living) || !living.isAlive()) continue;
            int mobColor = EntityTexturePalette.starColorFor(living);
            Vec3 entityPos = living.getPosition(partial);
            Vec3 entityAnchor = entityPos.add(0.0, living.getBbHeight() + 0.38, 0.0).subtract(camPos);
            Vec3 diskOffset = LibraSkyRenderer.projectOffsetToDisk(entityPos.x - ownerPos.x, entityPos.z - ownerPos.z);
            Vec3 diskNode = canopyCenter.add(diskOffset.x, -0.02, diskOffset.z);
            ConstellationRenderer.connection(skyStars, libraFulcrum, diskNode, 0.072,
                    FastColor.ARGB32.lerp(0.45F, mobColor, LibraSkyRenderer.COLOR_LIBRA_THEME),
                    verdict ? 1F : LibraSkyRenderer.easeOutCubic(progress), alpha * 0.72F,
                    Math.max(progress, verdictFlare) * 0.70F);
            ConstellationRenderer.star(skyStars, diskNode, camRight, camUp, 0.14, mobColor, alpha, 0.75F);
            LibraSkyRenderer.drawStraightStarCord(xrayRibbons, xrayStars, diskNode, entityAnchor, camRight, camUp,
                    mobColor, 0.75F, Math.max(progress, verdictFlare), alpha, -1F);
        }
    }

    private static double unifiedDebt(LibraDebt state, LivingEntity entity) {
        double individual = state.entityDebt(entity.getUUID());
        if (individual > 1.0E-5) return individual;
        if (entity instanceof Player) return 0.0;
        return state.speciesDebt(entity.getType());
    }

    private static int resolveEntityStarColor(int entityId) {
        if (effectLevel != null && entityId >= 0) {
            Entity entity = effectLevel.getEntity(entityId);
            if (entity != null) {
                return EntityTexturePalette.starColorFor(entity);
            }
        }
        return LibraSkyRenderer.COLOR_LIBRA_THEME;
    }

    static class JudgmentVisual {

        final int targetId;
        final float ratio;
        final int mobColor;
        final long startTick;
        final int delay;
        Vec3 anchor;

        JudgmentVisual(int targetId, Vec3 anchor, float ratio, int mobColor, long startTick, int delay) {
            this.targetId = targetId;
            this.anchor = anchor;
            this.ratio = ratio;
            this.mobColor = mobColor;
            this.startTick = startTick;
            this.delay = delay;
        }

        void updateAnchor() {
            this.anchor = resolveEntityCenter(this.targetId, this.anchor);
        }
    }

    static class EquinoxCutVisual {

        static final int DURATION = 16;

        final int targetId;
        final float ratio;
        final int mobColor;
        final double scale;
        final long startTick;
        Vec3 anchor;

        EquinoxCutVisual(int targetId, Vec3 anchor, float ratio, int mobColor, double scale, long startTick) {
            this.targetId = targetId;
            this.anchor = anchor;
            this.ratio = ratio;
            this.mobColor = mobColor;
            this.scale = scale;
            this.startTick = startTick;
        }

        void updateAnchor() {
            this.anchor = resolveEntityCenter(this.targetId, this.anchor);
        }
    }

    static class WeighSurgeVisual {

        final int attackerId;
        final float ratio;
        final int mobColor;
        final long startTick;
        final int duration;
        final double launchAngle;
        final double launchRadius;
        final double launchLift;
        final float ctrlBias;
        Vec3 anchor;

        WeighSurgeVisual(int attackerId, Vec3 anchor, float ratio, int mobColor, long startTick, int duration,
                         double launchAngle, double launchRadius, double launchLift, float ctrlBias) {
            this.attackerId = attackerId;
            this.anchor = anchor;
            this.ratio = ratio;
            this.mobColor = mobColor;
            this.startTick = startTick;
            this.duration = duration;
            this.launchAngle = launchAngle;
            this.launchRadius = launchRadius;
            this.launchLift = launchLift;
            this.ctrlBias = ctrlBias;
        }

        void updateAnchor() {
            this.anchor = resolveEntityCenter(this.attackerId, this.anchor);
        }
    }

    record KarmaAscentVisual(int ownerId, Vec3 fromPos, int mobColor, long startTick, int duration,
                             double launchAngle, double launchRadius, double launchLift, float ctrlBias) {
    }

    record DiskRippleVisual(double offsetX, double offsetZ, long startTick, int duration,
                            int color, double maxRadius) {
    }

    record InnocentVisual(int targetId, Vec3 anchor, long startTick, int duration) {
    }

    private static class GrandCanopyVisual {

        final int ownerId;
        final long startTick;
        Vec3 anchor;
        long lastSyncTick;
        List<Integer> linkedIds = List.of();
        long verdictTick = -1L;
        int verdictDuration = 26;

        GrandCanopyVisual(int ownerId, Vec3 anchor, long startTick) {
            this.ownerId = ownerId;
            this.anchor = anchor;
            this.startTick = startTick;
            this.lastSyncTick = startTick;
        }
    }
}
