package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.event.handler.LibraInputHandler;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.EntityTexturePalette;
import com.fly.astraladdon.client.render.LibraItemRenderer;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.libra.LibraDebt;
import com.fly.astraladdon.common.visual.LibraEffect;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarConnection;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class LibraEffects {
    private static final int COLOR_MOON_WHITE = 0xFFFFFF;
    private static final int COLOR_ICE_WHITE = 0xEAF4FF;
    private static final int COLOR_STAR_SILVER = 0xCFE6FF;
    private static final int COLOR_LIBRA_THEME = ConstellationsAA.LIBRA_THEME_COLOR.getColor() & 0xFFFFFF;

    private static final ColorWrapper FX_WHITE = ColorWrapper.of(248, 252, 255);
    private static final ColorWrapper FX_LIBRA = ConstellationsAA.LIBRA_THEME_COLOR;

    private static final ResourceLocation STAR_LINE_TEX =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/environment/star_line.png");

    // Streamlined persistent sky disk geometry: single clean outer rim, open starfield, compact Libra at core
    private static final double BASE_CANOPY_HEIGHT = 15.0;
    private static final double CHARGE_CANOPY_HEIGHT = 11.2;
    private static final double DISK_OUTER_RADIUS = 17.0;
    private static final double DISK_PROJECTION_RADIUS = 15.2;
    private static final double LIBRA_WORLD_SPAN = 4.2;
    private static final double LIBRA_CLEAR_RADIUS = 2.6;

    private static final RenderType STAR_LINE = PixelStar.renderType(
            "libra_star_line", false, STAR_LINE_TEX, Blending.ADDITIVE_ALPHA);

    private static final RenderType STAR_LINE_XRAY = PixelStar.renderType(
            "libra_star_line_xray", true, STAR_LINE_TEX, Blending.ADDITIVE_ALPHA);

    private static final RenderType STARS_DEPTH = RenderType.create(
            AstralAddon.key("libra_stars_depth").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final RenderType STARS_XRAY = RenderType.create(
            AstralAddon.key("libra_stars_xray").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepth()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final RenderType RIBBONS_XRAY = RenderType.create(
            AstralAddon.key("libra_ribbons_xray").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepth()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final int RING_SEGMENTS = 96;
    private static final double[] RING_COS = new double[RING_SEGMENTS + 1];
    private static final double[] RING_SIN = new double[RING_SEGMENTS + 1];

    // Dense pale-whitish delicate four-point field stars (280 stars)
    private static final int FIELD_STAR_COUNT = 280;
    private static final FieldStar[] FIELD_STARS = buildFieldStars();
    private static final int[][] FIELD_WHISPERS = buildFieldWhispers(FIELD_STARS);

    static {
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double a = i * Math.TAU / RING_SEGMENTS;
            RING_COS[i] = Math.cos(a);
            RING_SIN[i] = Math.sin(a);
        }
    }

    private static ClientLevel effectLevel;
    private static float prevCanopyVis;
    private static float canopyVis;
    private static float prevDiskHeight = (float) BASE_CANOPY_HEIGHT;
    private static float diskHeight = (float) BASE_CANOPY_HEIGHT;
    private static double diskSpin;
    private static double prevDiskSpin;
    private static long localVerdictTick = -1000L;
    private static int localVerdictDuration = 28;
    private static long localSinglePulseTick = -1000L;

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

    private static <T> void addCapped(List<T> list, T element) {
        if (list.size() >= MAX_VISUAL_QUEUE) {
            list.removeFirst();
        }
        list.add(element);
    }

    private LibraEffects() {}

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(STAR_LINE);
        event.registerRenderBuffer(STAR_LINE_XRAY);
        event.registerRenderBuffer(STARS_DEPTH);
        event.registerRenderBuffer(STARS_XRAY);
        event.registerRenderBuffer(RIBBONS_XRAY);
    }

    public static boolean isLinkedEntity(Entity entity) {
        return effectLevel != null
                && !LINKED_OUTLINES.isEmpty()
                && entity.level() == effectLevel
                && entity instanceof LivingEntity living
                && living.isAlive()
                && LINKED_OUTLINES.containsKey(entity.getId());
    }

    public static int linkedOutlineColor(Entity entity) {
        return LINKED_OUTLINES.getOrDefault(entity.getId(), COLOR_LIBRA_THEME);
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

    private static void useLevel(ClientLevel current) {
        if (effectLevel != current) {
            effectLevel = current;
            prevCanopyVis = canopyVis = 0F;
            prevDiskHeight = diskHeight = (float) BASE_CANOPY_HEIGHT;
            prevDiskSpin = diskSpin = 0.0;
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

    public static void handle(LibraEffect effect) {
        var client = Minecraft.getInstance();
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
                        var rng = effectLevel.random;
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
                    Vec3 mapped = projectOffsetToDisk(pos.x - playerPos.x, pos.z - playerPos.z);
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
                    Vec3 mapped = projectOffsetToDisk(pos.x - playerPos.x, pos.z - playerPos.z);
                    addCapped(DISK_RIPPLES, new DiskRippleVisual(mapped.x, mapped.z, now, 14, mobColor, 1.9));
                }
                spawnCutSparks(pos, scale, mobColor);
            }
            case KARMA_SEED -> {
                int mobColor = resolveEntityStarColor(effect.targetId());
                var rng = effectLevel.random;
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
                    DISK_RIPPLES.add(new DiskRippleVisual(0.0, 0.0, now, 24, COLOR_LIBRA_THEME, 5.8));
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

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null || client.isPaused()) return;
        long now = effectLevel.getGameTime();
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
        float targetHeight = (float) Mth.lerp(easeInOutCubic(press), BASE_CANOPY_HEIGHT, CHARGE_CANOPY_HEIGHT);
        diskHeight = Mth.lerp(0.22F, diskHeight, targetHeight);

        prevDiskSpin = diskSpin;
        diskSpin += 0.0024 + charge * 0.024 + verdictHold * 0.010;

        JUDGMENTS.removeIf(j -> {
            j.updateAnchor();
            return now - j.startTick >= j.delay + 7;
        });
        CUTS.removeIf(c -> {
            c.updateAnchor();
            return now - c.startTick >= EquinoxCutVisual.DURATION;
        });
        WEIGH_SURGES.removeIf(w -> {
            w.updateAnchor();
            long elapsed = now - w.startTick;
            if (elapsed == w.duration && player != null) {
                Vec3 mapped = projectOffsetToDisk(w.anchor.x - player.getX(), w.anchor.z - player.getZ());
                DISK_RIPPLES.add(new DiskRippleVisual(mapped.x, mapped.z, now, 13, w.mobColor, 1.4));
            }
            return elapsed >= w.duration + 5;
        });
        KARMA_ASCENTS.removeIf(k -> now - k.startTick >= k.duration + 5);
        DISK_RIPPLES.removeIf(r -> now - r.startTick >= r.duration);
        INNOCENTS.removeIf(i -> now - i.startTick >= i.duration);
        REMOTE_CANOPIES.values().removeIf(g -> {
            if (g.verdictTick >= 0) {
                return now - g.verdictTick >= g.verdictDuration;
            }
            return now - g.lastSyncTick > 10;
        });
        REMOTE_LEFT_CAST_TICK.values().removeIf(t -> now - t > LibraInputHandler.LEFT_CAST_TICKS + 4);
        REMOTE_VERDICT_TICK.values().removeIf(t -> now - t > LibraInputHandler.VERDICT_KICK_TICKS + 4);
        LibraItemRenderer.tickEvokerPoses(effectLevel, now);

        // Refresh client-side glowing highlight map and cached debtor IDs once per tick (avoid per-frame entity scans)
        LINKED_OUTLINES.clear();
        CACHED_DEBTOR_IDS.clear();
        if (recording && player != null) {
            LibraDebt debtState = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);
            if (debtState != null && !debtState.isEmpty()) {
                double scanRadius = LibraCombat.castRange();
                AABB scanBounds = player.getBoundingBox().inflate(scanRadius);
                double scanSqr = scanRadius * scanRadius;
                for (LivingEntity entity : effectLevel.getEntitiesOfClass(LivingEntity.class, scanBounds, e ->
                        e != player && e.isAlive() && !e.isSpectator())) {
                    if (entity.distanceToSqr(player) > scanSqr) continue;
                    if (unifiedDebt(debtState, entity) > 1.0E-5) {
                        CACHED_DEBTOR_IDS.add(entity.getId());
                        LINKED_OUTLINES.put(entity.getId(), EntityTexturePalette.starColorFor(entity));
                    }
                }
            }
        }
        for (JudgmentVisual j : JUDGMENTS) {
            Entity raw = effectLevel.getEntity(j.targetId);
            if (raw instanceof LivingEntity living && living.isAlive()) {
                LINKED_OUTLINES.putIfAbsent(j.targetId, j.mobColor);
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

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = effectLevel.getGameTime();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();

        // 1. Third-person / multiplayer gravity-locked 3D Libra slowly rotating overhead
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

        Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();

        VertexConsumer starLines = buffers.getBuffer(STAR_LINE);
        VertexConsumer skyStars = buffers.getBuffer(STARS_DEPTH);
        VertexConsumer xrayLines = buffers.getBuffer(STAR_LINE_XRAY);
        VertexConsumer xrayStars = buffers.getBuffer(STARS_XRAY);
        VertexConsumer xrayRibbons = buffers.getBuffer(RIBBONS_XRAY);

        Vec3 localCanopyWorld = null;
        if (hasPersistent) {
            LocalPlayer player = client.player;
            double h = Mth.lerp(partial, prevDiskHeight, diskHeight);
            Vec3 playerPos = player.getPosition(partial);
            localCanopyWorld = playerPos.add(0, h, 0);
            renderLocalPersistentCanopy(starLines, skyStars, xrayRibbons, xrayStars, player, playerPos,
                    localCanopyWorld, camPos, camRight, camUp, vis, now, partial);
        }

        for (GrandCanopyVisual remote : REMOTE_CANOPIES.values()) {
            renderRemoteCanopy(starLines, skyStars, xrayRibbons, xrayStars, camPos, camRight, camUp, remote, now, partial);
        }

        for (WeighSurgeVisual surge : WEIGH_SURGES) {
            if (localCanopyWorld != null && client.player != null) {
                renderWeighSurge(xrayRibbons, xrayStars, client.player.getPosition(partial), localCanopyWorld,
                        camPos, camRight, camUp, surge, now, partial);
            }
        }
        for (KarmaAscentVisual ascent : KARMA_ASCENTS) {
            renderKarmaAscent(xrayRibbons, xrayStars, camPos, camRight, camUp, ascent, now, partial);
        }

        for (InnocentVisual innocent : INNOCENTS) {
            renderInnocent(xrayStars, xrayLines, camPos, camRight, camUp, innocent, now, partial);
        }
        for (JudgmentVisual judgment : JUDGMENTS) {
            renderJudgment(xrayStars, xrayRibbons, camPos, camRight, camUp, judgment, now, partial);
        }
        for (EquinoxCutVisual cut : CUTS) {
            renderEquinoxCut(xrayStars, camPos, camRight, cut, now, partial);
        }

        buffers.endBatch(STAR_LINE);
        buffers.endBatch(STARS_DEPTH);
        buffers.endBatch(RIBBONS_XRAY);
        buffers.endBatch(STAR_LINE_XRAY);
        buffers.endBatch(STARS_XRAY);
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
        float verdictT = inVerdict ? Mth.clamp(verdictAge / localVerdictDuration, 0F, 1F) : 0F;
        float verdictFlare = inVerdict ? (1F - verdictT) * (1F - verdictT) : 0F;

        float singleAge = now - localSinglePulseTick + partial;
        float singlePulse = (singleAge >= 0F && singleAge < 14F)
                ? (1F - singleAge / 14F) * (1F - singleAge / 14F)
                : 0F;

        double spin = Mth.lerp(partial, prevDiskSpin, diskSpin);
        Vec3 libraFulcrum = libraFulcrumPos(canopyCenter, spin);
        float time = (now % 24000L) + partial;
        float alpha = easeOutCubic(visibility);
        float activeBoost = Math.max(Math.max(charge, verdictFlare), singlePulse * 0.65F);

        renderCelestialDiskGeometry(starLines, skyStars, canopyCenter, camRight, camUp,
                spin, time, alpha, activeBoost, charge, Math.max(verdictFlare, singlePulse * 0.70F));

        if (inVerdict) {
            double waveR = Mth.lerp(easeOutCubic(verdictT), 0.8, DISK_OUTER_RADIUS);
            drawFeatheredDiskRing(starLines, canopyCenter, waveR, 0.56 * (1F - verdictT * 0.42F),
                    COLOR_LIBRA_THEME, verdictFlare * 0.88F);
            drawFeatheredDiskRing(starLines, canopyCenter, waveR * 0.985, 0.16 * (1F - verdictT * 0.45F),
                    COLOR_MOON_WHITE, verdictFlare);
            if (verdictT > 0.42F) {
                float rimT = (verdictT - 0.42F) / 0.58F;
                float rimGlowAlpha = Mth.sin(rimT * Mth.PI) * 0.72F;
                drawFeatheredDiskRing(starLines, canopyCenter, DISK_OUTER_RADIUS, 0.48, COLOR_MOON_WHITE, rimGlowAlpha);
            }
        }

        for (DiskRippleVisual r : DISK_RIPPLES) {
            float age = now - r.startTick + partial;
            if (age < 0F || age >= r.duration) continue;
            float t = age / r.duration;
            float rAlpha = (1F - t) * (1F - t) * alpha * 0.65F;
            Vec3 rCenter = canopyCenter.add(r.offsetX, 0.02, r.offsetZ);
            drawFeatheredDiskRing(starLines, rCenter, 0.18 + easeOutCubic(t) * r.maxRadius,
                    0.09 * (1F - t * 0.45F), r.color, rAlpha);
        }

        Map<Integer, JudgmentVisual> activeJudgments = new HashMap<>();
        for (JudgmentVisual j : JUDGMENTS) {
            activeJudgments.put(j.targetId, j);
        }

        boolean holdingLibra = player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA);
        int hoveredId = holdingLibra ? LibraInputHandler.hoveredTargetId() : -1;
        Set<Integer> renderedCordIds = new HashSet<>();

        // 1. Render sky stars & calm straight X-ray Star-Cords for every tick-cached living debtor in range
        if (debtState != null && !debtState.isEmpty() && !CACHED_DEBTOR_IDS.isEmpty()) {
            double castRange = LibraCombat.castRange();
            double scanSqr = castRange * castRange;
            double grandSqr = castRange * castRange;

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
                boolean inGrandRange = distSqr <= grandSqr && debtState.entityDebt(entity.getUUID()) > 1.0E-5;
                int mobColor = EntityTexturePalette.starColorFor(entity);

                JudgmentVisual j = activeJudgments.get(entity.getId());
                float judgeProgress = computeJudgeDescent(j, now, partial);
                float judgeFlash = computeJudgeFlash(j, now, partial);
                float grandLock = inGrandRange ? Math.max(charge, verdictFlare) : 0F;
                float diskRayProgress = judgeFlash > 0F ? 1F : (inGrandRange && charge > 0.02F ? easeOutCubic(charge) : (inGrandRange && verdictFlare > 0.02F ? 1F : 0F));
                float diskRayAlpha = Math.max(grandLock, judgeFlash);

                float emphasis = Math.max(hovered ? 0.90F : 0F, Math.max(grandLock, judgeFlash));
                renderDebtorSkyLink(xrayRibbons, skyStars, xrayStars, playerPos, canopyCenter, libraFulcrum,
                        camPos, camRight, camUp, entity, mobColor, ratio, emphasis, alpha, time, partial, hovered,
                        diskRayProgress, diskRayAlpha, judgeProgress);
            }
        }

        // 2. Keep sky star & straight X-ray Star-Cord connected on any target currently undergoing judgment until it dies!
        for (JudgmentVisual j : JUDGMENTS) {
            if (renderedCordIds.contains(j.targetId)) continue;
            Entity raw = effectLevel.getEntity(j.targetId);
            if (!(raw instanceof LivingEntity entity) || !entity.isAlive()) continue;
            float age = now - j.startTick + partial;
            float fade = age > j.delay ? 1F - Mth.clamp((age - j.delay) / 7F, 0F, 1F) : 1F;
            if (fade <= 0.02F) continue;
            renderedCordIds.add(entity.getId());
            float judgeProgress = computeJudgeDescent(j, now, partial);
            float judgeFlash = computeJudgeFlash(j, now, partial);
            renderDebtorSkyLink(xrayRibbons, skyStars, xrayStars, playerPos, canopyCenter, libraFulcrum,
                    camPos, camRight, camUp, entity, j.mobColor, j.ratio, Math.max(0.85F, judgeFlash),
                    alpha * fade, time, partial, false, 1F, judgeFlash, judgeProgress);
        }
    }

    private static float computeJudgeDescent(JudgmentVisual j, long now, float partial) {
        if (j == null) return -1F;
        float age = now - j.startTick + partial;
        if (age < 0F || age > j.delay) return -1F;
        return Mth.clamp(age / Math.max(1F, j.delay), 0F, 1F);
    }

    private static float computeJudgeFlash(JudgmentVisual j, long now, float partial) {
        if (j == null) return 0F;
        float age = now - j.startTick + partial;
        if (age < 0F || age > j.delay + 7F) return 0F;
        if (age <= j.delay) {
            return 0.65F + 0.35F * Mth.clamp(age / Math.max(1F, j.delay), 0F, 1F);
        }
        return 1F - Mth.clamp((age - j.delay) / 7F, 0F, 1F);
    }

    private static void renderDebtorSkyLink(VertexConsumer xrayRibbons, VertexConsumer skyStars,
                                            VertexConsumer xrayStars,
                                            Vec3 playerPos, Vec3 canopyCenter, Vec3 libraFulcrum,
                                            Vec3 camPos, Vec3 camRight, Vec3 camUp, LivingEntity entity,
                                            int mobColor, float ratio, float emphasis,
                                            float alpha, float time, float partial, boolean hovered,
                                            float diskRayProgress, float diskRayAlpha, float judgeProgress) {
        Vec3 ePos = entity.getPosition(partial);
        // Anchor cleanly ABOVE the creature's head/hitbox so the X-ray cord never clips inside the model!
        Vec3 eAnchor = ePos.add(0, entity.getBbHeight() + 0.38, 0).subtract(camPos);
        Vec3 diskOffset = projectOffsetToDisk(ePos.x - playerPos.x, ePos.z - playerPos.z);
        Vec3 diskNode = canopyCenter.add(diskOffset.x, -0.02, diskOffset.z);

        // During Left-Click judgment or Right-Click Grand Equinox charge/verdict, connect from Libra's central fulcrum star to debtor star!
        if (diskRayProgress > 0.02F && diskRayAlpha > 0.02F) {
            int rayColor = FastColor.ARGB32.lerp(diskRayAlpha * 0.55F, mobColor, COLOR_LIBRA_THEME);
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

        drawStraightStarCord(xrayRibbons, xrayStars, diskNode, eAnchor, camRight, camUp,
                mobColor, ratio, emphasis, alpha, judgeProgress);

        if (hovered) {
            renderDebtorMiniAxis(xrayStars, eAnchor, camRight, camUp, entity.getBbWidth(), ratio, mobColor, alpha * 0.92F, time);
        }
    }

    private static void renderRemoteCanopy(VertexConsumer starLines, VertexConsumer skyStars,
                                           VertexConsumer xrayRibbons, VertexConsumer xrayStars,
                                           Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                           GrandCanopyVisual g, long now, float partial) {
        Entity owner = effectLevel.getEntity(g.ownerId);
        Vec3 ownerPos = owner != null ? owner.getPosition(partial) : g.anchor;
        boolean verdict = g.verdictTick >= 0;
        float progress;
        float alpha;
        float verdictFlare = 0F;
        if (!verdict) {
            float age = now - g.startTick + partial;
            progress = Mth.clamp(age / LibraCombat.GRAND_CHARGE_TICKS, 0F, 1F);
            alpha = easeOutCubic(Mth.clamp(age / 5F, 0F, 1F)) * 0.92F;
        } else {
            float post = now - g.verdictTick + partial;
            float t = Mth.clamp(post / g.verdictDuration, 0F, 1F);
            progress = 1F;
            alpha = (1F - t) * (1F - t);
            verdictFlare = alpha;
        }
        if (alpha <= 0.02F) return;

        double height = Mth.lerp(easeInOutCubic(progress), BASE_CANOPY_HEIGHT, CHARGE_CANOPY_HEIGHT);
        Vec3 canopyCenter = ownerPos.add(0, height, 0).subtract(camPos);
        float time = (now % 24000L) + partial;
        double spin = time * 0.012;
        Vec3 libraFulcrum = libraFulcrumPos(canopyCenter, spin);

        renderCelestialDiskGeometry(starLines, skyStars, canopyCenter, camRight, camUp,
                spin, time, alpha, Math.max(progress, verdictFlare), verdict ? 0F : progress, verdictFlare);

        if (verdict) {
            float t = Mth.clamp((now - g.verdictTick + partial) / g.verdictDuration, 0F, 1F);
            double waveR = Mth.lerp(easeOutCubic(t), 0.8, DISK_OUTER_RADIUS);
            drawFeatheredDiskRing(starLines, canopyCenter, waveR, 0.52 * (1F - t * 0.45F), COLOR_LIBRA_THEME, alpha * 0.85F);
            drawFeatheredDiskRing(starLines, canopyCenter, waveR * 0.985, 0.15 * (1F - t * 0.45F), COLOR_MOON_WHITE, alpha);
        }

        for (int id : g.linkedIds) {
            Entity debtor = effectLevel.getEntity(id);
            if (!(debtor instanceof LivingEntity living) || !living.isAlive()) continue;
            int mobColor = EntityTexturePalette.starColorFor(living);
            Vec3 ePos = living.getPosition(partial);
            Vec3 eAnchor = ePos.add(0, living.getBbHeight() + 0.38, 0).subtract(camPos);
            Vec3 diskOffset = projectOffsetToDisk(ePos.x - ownerPos.x, ePos.z - ownerPos.z);
            Vec3 diskNode = canopyCenter.add(diskOffset.x, -0.02, diskOffset.z);
            ConstellationRenderer.connection(skyStars, libraFulcrum, diskNode, 0.072,
                    FastColor.ARGB32.lerp(0.45F, mobColor, COLOR_LIBRA_THEME),
                    verdict ? 1F : easeOutCubic(progress), alpha * 0.72F, Math.max(progress, verdictFlare) * 0.70F);
            ConstellationRenderer.star(skyStars, diskNode, camRight, camUp, 0.14, mobColor, alpha, 0.75F);
            drawStraightStarCord(xrayRibbons, xrayStars, diskNode, eAnchor, camRight, camUp,
                    mobColor, 0.75F, Math.max(progress, verdictFlare), alpha, -1F);
        }
    }

    /**
     * Minimalist, spacious Astronomical Sky Disk:
     * - ONE single gossamer-feathered outer celestial rim (no concentric clutter, no inner ring around Libra)
     * - 4 clean cardinal equinox anchor stars on the outer rim
     * - 280 delicate pale-whitish twinkling four-point field stars
     * - Compact standalone Libra constellation floating freely in the open center
     */
    private static void renderCelestialDiskGeometry(VertexConsumer starLines, VertexConsumer skyStars,
                                                    Vec3 canopyCenter, Vec3 camRight, Vec3 camUp,
                                                    double spin, float time, float alpha, float activeBoost,
                                                    float charge, float verdictFlare) {
        if (alpha <= 0.01F) return;

        float calmAlpha = alpha * Mth.lerp(activeBoost, 0.48F, 0.95F);
        int rimGlow = FastColor.ARGB32.lerp(activeBoost * 0.45F, COLOR_STAR_SILVER, COLOR_MOON_WHITE);

        // 1. Single clean, airy feathered outer horizon ring + 4 cardinal equinox stars
        drawFeatheredDiskRing(starLines, canopyCenter, DISK_OUTER_RADIUS, 0.28 + activeBoost * 0.08, rimGlow, calmAlpha * 0.34F);
        drawFeatheredDiskRing(starLines, canopyCenter, DISK_OUTER_RADIUS, 0.068, COLOR_MOON_WHITE, calmAlpha * 0.70F);
        for (int i = 0; i < 4; i++) {
            double a = spin + i * (Math.PI * 0.5);
            Vec3 pt = canopyCenter.add(Math.cos(a) * DISK_OUTER_RADIUS, 0, Math.sin(a) * DISK_OUTER_RADIUS);
            ConstellationRenderer.star(skyStars, pt, camRight, camUp, 0.095 + activeBoost * 0.035,
                    COLOR_LIBRA_THEME, calmAlpha * 0.88F, 0.20F + activeBoost * 0.50F);
        }

        // 2. Delicate Pale-Whitish Field Stars (compact vertex path for smooth frame pacing)
        double cosS = Math.cos(spin);
        double sinS = Math.sin(spin);
        int particleStride = switch (Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 3;
            case DECREASED -> 2;
            case ALL -> 1;
        };
        int configStride = Math.max(1, (int) Math.round(1.0 / Math.max(0.25, com.fly.astraladdon.common.config.ModConfigAA.starfieldDensity())));
        int starStride = Math.max(particleStride, configStride);
        Vec3[] fieldWorld = new Vec3[FIELD_STAR_COUNT];
        for (int i = 0; i < FIELD_STAR_COUNT; i++) {
            FieldStar fs = FIELD_STARS[i];
            double wx = fs.x * cosS - fs.z * sinS;
            double wz = fs.x * sinS + fs.z * cosS;
            Vec3 pos = canopyCenter.add(wx, fs.yOffset, wz);
            fieldWorld[i] = pos;
            if (i % starStride != 0 && !fs.bright) continue;

            float twinkle = 0.56F + 0.44F * Mth.sin(time * fs.twinkleSpeed + fs.phase);
            float starAlpha = alpha * Mth.lerp(activeBoost, 0.62F, 0.96F) * twinkle;
            double size = fs.size * (1.0 + activeBoost * 0.20);
            if (fs.bright) {
                ConstellationRenderer.star(skyStars, pos, camRight, camUp, size, fs.color, starAlpha,
                        0.14F + activeBoost * 0.38F);
            } else {
                drawCompactFieldStar(skyStars, pos, camRight, camUp, size, fs.color, starAlpha);
            }

            if (charge > 0.08F && fs.bright) {
                double prevAngle = spin - charge * 0.085;
                double px = fs.x * Math.cos(prevAngle) - fs.z * Math.sin(prevAngle);
                double pz = fs.x * Math.sin(prevAngle) + fs.z * Math.cos(prevAngle);
                Vec3 prevPos = canopyCenter.add(px, fs.yOffset, pz);
                Vec3 radial = new Vec3(wx, 0, wz).normalize().scale(0.045);
                drawFeatheredQuad(starLines, prevPos, pos, radial, radial, fs.color, 0F, starAlpha * charge * 0.56F);
            }
        }

        // Subtle distant background asterism whispers
        float whisperAlpha = alpha * Mth.lerp(activeBoost, 0.13F, 0.28F);
        for (int[] pair : FIELD_WHISPERS) {
            Vec3 a = fieldWorld[pair[0]];
            Vec3 b = fieldWorld[pair[1]];
            Vec3 tang = b.subtract(a);
            Vec3 side = new Vec3(-tang.z, 0, tang.x);
            if (side.lengthSqr() > 1.0E-6) {
                side = side.normalize().scale(0.040);
                drawFeatheredQuad(starLines, a, b, side, side, COLOR_ICE_WHITE, whisperAlpha, whisperAlpha);
            }
        }

        // 3. Compact Standalone Libra Constellation floating freely at the open center (NO surrounding ring!)
        BaseConstellation libra = ConstellationsAA.LIBRA;
        int themeRgb = libra.getConstellationColor().getColor() & 0xFFFFFF;
        int lineRgb = verdictFlare > 0.25F ? FastColor.ARGB32.lerp(verdictFlare, themeRgb, COLOR_MOON_WHITE) : themeRgb;
        float libraAlpha = alpha * Mth.lerp(activeBoost, 0.86F, 1.0F);
        float libraFlare = Mth.clamp(0.14F + activeBoost * 0.78F, 0F, 1F);
        double gridScale = LIBRA_WORLD_SPAN / BaseConstellation.STAR_GRID_WIDTH_HEIGHT;
        double halfGrid = BaseConstellation.STAR_GRID_WIDTH_HEIGHT * 0.5;

        for (StarConnection conn : libra.getStarConnections()) {
            Vec3 from = constellationStarPos(canopyCenter, conn.getLeft(), halfGrid, gridScale, cosS, sinS);
            Vec3 to = constellationStarPos(canopyCenter, conn.getRight(), halfGrid, gridScale, cosS, sinS);
            ConstellationRenderer.connection(skyStars, from, to, 0.068, lineRgb, 1F, libraAlpha * 0.92F, libraFlare);
        }

        for (StarLocation star : libra.getStars()) {
            Vec3 pos = constellationStarPos(canopyCenter, star, halfGrid, gridScale, cosS, sinS);
            boolean fulcrum = star.x() == 16 && star.y() == 12;
            boolean primary = fulcrum || star.y() == 12 || (star.x() == 16 && star.y() == 4);
            double starSize = fulcrum ? 0.090 : (primary ? 0.066 : 0.048);
            ConstellationRenderer.star(skyStars, pos, camRight, camUp, starSize,
                    fulcrum ? COLOR_MOON_WHITE : themeRgb, libraAlpha, libraFlare);
        }
    }

    /**
     * Taut, straight, see-through Astral Star-Cord using continuous shared-vertex StarRainTrail.strip ribbons:
     * - Mathematically straight line from sky-disk star straight down to an anchor cleanly ABOVE the creature's head
     * - Completely calm and austere at rest (NO idle beads or noise)
     * - During active judgment (judgeProgress in [0, 1]), the cord ignites white-gold and fires a single
     *   sleek verdict star-pulse straight down from the sky star to the crown anchor timed to impact!
     */
    private static void drawStraightStarCord(VertexConsumer ribbons, VertexConsumer stars,
                                             Vec3 topStar, Vec3 mobAnchor, Vec3 camRight, Vec3 camUp,
                                             int mobColor, float debtRatio, float emphasis,
                                             float canopyAlpha, float judgeProgress) {
        Vec3 dir = mobAnchor.subtract(topStar);
        if (dir.lengthSqr() < 1.0E-6) return;

        float normDebt = Mth.clamp(debtRatio, 0F, 1F);
        float overDebt = Mth.clamp(debtRatio - 1.0F, 0F, 1.0F);
        boolean judging = judgeProgress >= 0F;

        double outerHalfW = (0.026 + normDebt * 0.064 + overDebt * 0.038) * (1.0 + emphasis * 0.42);
        double midHalfW = outerHalfW * 0.48;
        double coreHalfW = outerHalfW * 0.22;
        float cordAlpha = canopyAlpha * Mth.clamp(0.28F + normDebt * 0.52F + overDebt * 0.16F + emphasis * 0.28F, 0F, 1F);

        int outerRgb = FastColor.ARGB32.lerp(emphasis * 0.42F, mobColor, judging ? COLOR_LIBRA_THEME : COLOR_MOON_WHITE);
        int coreRgb = FastColor.ARGB32.lerp(judging ? 0.88F : 0.72F, mobColor, COLOR_MOON_WHITE);

        // Straight line sampled at 10 collinear points for smooth perspective billboarding & graceful tip taper
        int steps = 10;
        Vec3 prevPos = topStar;
        Vec3 prevSide = ribbonSide(prevPos, dir, camRight);
        float prevProf = 0.48F;

        for (int i = 1; i <= steps; i++) {
            float u = i / (float) steps;
            Vec3 curPos = topStar.lerp(mobAnchor, u);
            Vec3 curSide = ribbonSide(curPos, dir, camRight);
            if (curSide.dot(prevSide) < 0.0) curSide = curSide.scale(-1);

            // Smooth taper to a delicate fine point right above the creature's head
            float tipTaper = u > 0.85F ? Mth.lerp((u - 0.85F) / 0.15F, 1F, 0.22F) : 1F;
            float curProf = (0.48F + 0.52F * Mth.sin(u * Mth.PI)) * tipTaper;
            float a0 = cordAlpha * (0.48F + 0.52F * prevProf);
            float a1 = cordAlpha * (0.48F + 0.52F * curProf);

            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(outerHalfW * prevProf), curSide.scale(outerHalfW * curProf),
                    outerRgb, a0 * 0.28F, a1 * 0.28F);
            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(midHalfW * prevProf), curSide.scale(midHalfW * curProf),
                    outerRgb, a0 * 0.56F, a1 * 0.56F);
            StarRainTrail.strip(ribbons, prevPos, curPos,
                    prevSide.scale(coreHalfW * prevProf), curSide.scale(coreHalfW * curProf),
                    coreRgb, a0 * 0.92F, a1 * 0.92F);

            prevPos = curPos;
            prevSide = curSide;
            prevProf = curProf;
        }

        // ONLY during active Left/Right/Afterlife judgment: fire a razor-clean descending verdict star-pulse
        // straight down the cord from sky star (u=0) to crown anchor (u=1), arriving precisely at impact!
        if (judging) {
            float headU = easeInCubic(judgeProgress);
            float tailU = Math.max(0F, headU - 0.34F);
            float pulseFade = Mth.clamp(Math.min(judgeProgress * 5F, (1F - judgeProgress) * 6F + 0.35F), 0F, 1F);
            Vec3 headPt = topStar.lerp(mobAnchor, headU);
            Vec3 tailPt = topStar.lerp(mobAnchor, tailU);
            int pulseColor = FastColor.ARGB32.lerp(0.45F, mobColor, COLOR_LIBRA_THEME);
            drawStraightStarTrail(ribbons, headPt, tailPt, camRight,
                    pulseColor, 0.11, 0.042, canopyAlpha * pulseFade);
            ConstellationRenderer.star(stars, headPt, camRight, camUp, 0.105,
                    COLOR_MOON_WHITE, canopyAlpha * pulseFade, 0.72F);
        }
    }

    /**
     * Weigh Surge (when a creature hits you): randomized 3D launch direction sweeping up to the sky disk
     * with a Catmull-Rom TrailCurve + StarRainTrail.strip dual-layer tapered ribbon!
     */
    private static void renderWeighSurge(VertexConsumer ribbons, VertexConsumer stars,
                                         Vec3 playerPos, Vec3 canopyWorld,
                                         Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                         WeighSurgeVisual w, long now, float partial) {
        float age = now - w.startTick + partial;
        if (age < 0F || age >= w.duration + 5F) return;
        float t = Mth.clamp(age / w.duration, 0F, 1F);
        float fade = age > w.duration ? 1F - (age - w.duration) / 5F : 1F;

        Vec3 startWorld = resolveInterpolatedCenter(w.attackerId, w.anchor, partial);
        Vec3 diskOffset = projectOffsetToDisk(startWorld.x - playerPos.x, startWorld.z - playerPos.z);
        Vec3 start = startWorld.subtract(camPos);
        Vec3 end = canopyWorld.add(diskOffset.x, 0, diskOffset.z).subtract(camPos);

        // Randomized 360-degree burst launch direction & varied vertical loft so each hit sweeps uniquely
        Vec3 ctrl = start.lerp(end, w.ctrlBias).add(
                Math.cos(w.launchAngle) * w.launchRadius,
                w.launchLift,
                Math.sin(w.launchAngle) * w.launchRadius);

        float headProgress = easeOutCubic(t);
        float tailProgress = Math.max(0F, headProgress - 0.42F);

        int samples = 8;
        List<Vec3> controlPts = new ArrayList<>(samples + 1);
        for (int i = 0; i <= samples; i++) {
            float u = Mth.lerp(i / (float) samples, headProgress, tailProgress);
            controlPts.add(bezier(start, ctrl, end, u));
        }
        List<Vec3> smooth = TrailCurve.smooth(controlPts);
        drawSmoothTaperedTrail(ribbons, smooth, camRight, w.mobColor, 0.085, 0.030, fade);

        if (age <= w.duration + 1F) {
            Vec3 headPos = bezier(start, ctrl, end, headProgress);
            ConstellationRenderer.star(stars, headPos, camRight, camUp, 0.095 * fade, w.mobColor, fade, 0.65F);
        }
    }

    /**
     * Overflow Karma Ascent: graceful randomized sweeping star with TrailCurve + StarRainTrail.strip ribbon
     * rising into the center of the sky disk.
     */
    private static void renderKarmaAscent(VertexConsumer ribbons, VertexConsumer stars,
                                          Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                          KarmaAscentVisual k, long now, float partial) {
        float age = now - k.startTick + partial;
        if (age < 0F || age >= k.duration + 5F) return;
        float t = Mth.clamp(age / k.duration, 0F, 1F);
        float fade = age > k.duration ? 1F - (age - k.duration) / 5F : 1F;

        Entity owner = effectLevel.getEntity(k.ownerId);
        Vec3 start = k.fromPos.subtract(camPos);
        Vec3 end = owner != null
                ? owner.getPosition(partial).add(0, Mth.lerp(partial, prevDiskHeight, diskHeight), 0).subtract(camPos)
                : start.add(0, 12.0, 0);
        Vec3 ctrl = start.lerp(end, k.ctrlBias).add(
                Math.cos(k.launchAngle) * k.launchRadius,
                k.launchLift,
                Math.sin(k.launchAngle) * k.launchRadius);

        float headProgress = easeInOutCubic(t);
        float tailProgress = Math.max(0F, headProgress - 0.38F);

        int samples = 8;
        List<Vec3> controlPts = new ArrayList<>(samples + 1);
        for (int i = 0; i <= samples; i++) {
            float u = Mth.lerp(i / (float) samples, headProgress, tailProgress);
            controlPts.add(bezier(start, ctrl, end, u));
        }
        List<Vec3> smooth = TrailCurve.smooth(controlPts);
        drawSmoothTaperedTrail(ribbons, smooth, camRight, k.mobColor, 0.078, 0.028, fade);

        if (age <= k.duration + 1F) {
            Vec3 headPos = bezier(start, ctrl, end, headProgress);
            ConstellationRenderer.star(stars, headPos, camRight, camUp, 0.095 * fade, k.mobColor, fade, 0.60F);
        }
    }

    /**
     * Draws a seamless StarlightArrowTrail-style tapered dual-layer ribbon along a smooth polyline
     * (head at index 0, fading to a razor point at the tail).
     */
    private static void drawSmoothTaperedTrail(VertexConsumer ribbons, List<Vec3> curve, Vec3 camRight,
                                               int tint, double outerHalfW, double innerHalfW, float opacity) {
        if (curve.size() < 2 || opacity <= 0.01F) return;
        double totalLen = 0.0;
        for (int i = 1; i < curve.size(); i++) {
            totalLen += curve.get(i).distanceTo(curve.get(i - 1));
        }
        if (totalLen < 0.04) return;

        Vec3 prev = curve.getFirst();
        Vec3 prevSide = ribbonSide(prev, curve.get(1).subtract(prev), camRight);
        double travelled = 0.0;
        float startT = 1.0F;

        for (int i = 1; i < curve.size(); i++) {
            Vec3 cur = curve.get(i);
            double step = cur.distanceTo(prev);
            if (step < 1.0E-4) continue;
            Vec3 next = i + 1 < curve.size() ? curve.get(i + 1) : cur;
            Vec3 side = ribbonSide(cur, next.subtract(prev), camRight);
            if (side.dot(prevSide) < 0.0) side = side.scale(-1);

            travelled += step;
            float endT = (float) Math.max(0.0, 1.0 - travelled / totalLen);

            double w0 = outerHalfW * Math.pow(startT, 0.85);
            double w1 = outerHalfW * Math.pow(endT, 0.85);
            float a0 = 0.74F * opacity * (float) Math.pow(startT, 0.90);
            float a1 = 0.74F * opacity * (float) Math.pow(endT, 0.90);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(w0), side.scale(w1), tint, a0, a1);

            float c0 = Math.max(0F, (startT - 0.22F) / 0.78F);
            float c1 = Math.max(0F, (endT - 0.22F) / 0.78F);
            if (c0 > 0.001F || c1 > 0.001F) {
                StarRainTrail.strip(ribbons, prev, cur,
                        prevSide.scale(innerHalfW * c0 * c0), side.scale(innerHalfW * c1 * c1),
                        COLOR_MOON_WHITE, 0.92F * opacity * c0, 0.92F * opacity * c1);
            }

            prev = cur;
            prevSide = side;
            startT = endT;
        }
    }

    private static void drawStraightStarTrail(VertexConsumer ribbons, Vec3 head, Vec3 tail, Vec3 camRight,
                                              int tint, double outerHalfW, double innerHalfW, float opacity) {
        int segs = 4;
        List<Vec3> pts = new ArrayList<>(segs + 1);
        for (int i = 0; i <= segs; i++) {
            pts.add(head.lerp(tail, i / (float) segs));
        }
        drawSmoothTaperedTrail(ribbons, pts, camRight, tint, outerHalfW, innerHalfW, opacity);
    }

    private static void renderDebtorMiniAxis(VertexConsumer skyStars, Vec3 center, Vec3 camRight, Vec3 camUp,
                                             float entityWidth, float debt, int mobColor, float alpha, float time) {
        if (alpha <= 0.02F) return;
        float tiltRad = Mth.clamp(0.18F + debt * 0.48F, 0.18F, 0.90F);
        float sway = Mth.sin(time * 0.11F) * 0.03F;
        double span = Mth.clamp(entityWidth * 0.62, 0.46, 0.98);

        Vec3 horiz = horizontalRight(center, camRight);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 axisDir = horiz.scale(Math.cos(tiltRad + sway)).add(up.scale(-Math.sin(tiltRad + sway)));
        Vec3 south = center.subtract(axisDir.scale(span));
        Vec3 north = center.add(axisDir.scale(span));

        ConstellationRenderer.connection(skyStars, south, north, 0.056, mobColor, 1F, alpha * 0.88F, 0.28F);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, 0.044, COLOR_MOON_WHITE, alpha, 0.25F);
        ConstellationRenderer.star(skyStars, south, camRight, camUp, 0.050 + Math.min(debt, 1F) * 0.020,
                mobColor, alpha, 0.45F);
        ConstellationRenderer.star(skyStars, north, camRight, camUp, 0.038, COLOR_STAR_SILVER, alpha * 0.90F, 0.15F);
    }

    private static void renderInnocent(VertexConsumer skyStars, VertexConsumer starLines,
                                       Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                       InnocentVisual innocent, long now, float partial) {
        float t = Mth.clamp((now - innocent.startTick + partial) / innocent.duration, 0F, 1F);
        float alpha = Mth.sin(t * Mth.PI) * 0.72F;
        if (alpha <= 0.02F) return;

        Vec3 center = resolveInterpolatedCenter(innocent.targetId, innocent.anchor, partial).subtract(camPos);
        Vec3 horiz = horizontalRight(center, camRight);
        double span = 0.65 + t * 0.42;
        Vec3 left = center.subtract(horiz.scale(span));
        Vec3 right = center.add(horiz.scale(span));
        Vec3 up = new Vec3(0, 0.10, 0);

        drawFeatheredQuad(starLines, left, right, up, up, COLOR_STAR_SILVER, alpha * 0.85F, alpha * 0.85F);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, 0.055, COLOR_MOON_WHITE, alpha, 0.20F);
    }

    private static void renderJudgment(VertexConsumer skyStars, VertexConsumer ribbons,
                                       Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                       JudgmentVisual j, long now, float partial) {
        float age = now - j.startTick + partial;
        float total = j.delay + 7F;
        if (age < 0F || age >= total) return;

        Vec3 worldCenter = resolveInterpolatedCenter(j.targetId, j.anchor, partial);
        double scale = resolveEntityScale(j.targetId);
        Vec3 center = worldCenter.subtract(camPos);

        float unfold = easeOutCubic(Mth.clamp(age / 3.2F, 0F, 1F));
        float snapT = Mth.clamp((age - j.delay * 0.25F) / (j.delay * 0.75F), 0F, 1F);
        float snapEase = snapT < 1F ? easeInOutCubic(snapT) : 1F;
        float fadeOut = age > j.delay ? 1F - Mth.clamp((age - j.delay) / 7F, 0F, 1F) : 1F;
        float alpha = unfold * fadeOut;
        if (alpha <= 0.02F) return;

        float startAngle = Mth.clamp(0.34F + j.ratio * 0.50F, 0.34F, 1.04F);
        float currentAngle = startAngle * (1F - snapEase);
        if (age >= j.delay) {
            float post = age - j.delay;
            currentAngle = Mth.sin(post * 1.9F) * 0.032F * (1F - Mth.clamp(post / 4.5F, 0F, 1F));
        }

        double span = (1.18 + Math.min(j.ratio, 1.4) * 0.20) * scale * unfold;
        Vec3 horiz = horizontalRight(center, camRight);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 beamDir = horiz.scale(Math.cos(currentAngle)).add(up.scale(-Math.sin(currentAngle)));
        Vec3 south = center.subtract(beamDir.scale(span));
        Vec3 north = center.add(beamDir.scale(span));

        int accent = FastColor.ARGB32.lerp(0.35F, j.mobColor, COLOR_LIBRA_THEME);
        int beamColor = age >= j.delay ? COLOR_MOON_WHITE : FastColor.ARGB32.lerp(snapEase * 0.65F, accent, COLOR_MOON_WHITE);
        float flare = age >= j.delay ? fadeOut : snapEase * 0.75F;

        if (snapEase > 0.06F && age <= j.delay + 1.5F) {
            drawArcTrail(ribbons, center, horiz, up, span, startAngle, currentAngle, -1, accent, alpha * 0.62F, 0.026 * scale);
            drawArcTrail(ribbons, center, horiz, up, span, startAngle, currentAngle, 1, COLOR_STAR_SILVER, alpha * 0.55F, 0.022 * scale);
        }

        ConstellationRenderer.connection(skyStars, south, north, 0.095 * scale, beamColor, unfold, alpha * 0.96F, flare);
        ConstellationRenderer.star(skyStars, center, camRight, camUp, (0.075 + flare * 0.035) * scale,
                COLOR_MOON_WHITE, alpha, flare);
        ConstellationRenderer.star(skyStars, south, camRight, camUp, (0.078 + Math.min(j.ratio, 1.2) * 0.032) * scale,
                accent, alpha, Math.max(0.40F, flare));
        ConstellationRenderer.star(skyStars, north, camRight, camUp, (0.068 + flare * 0.024) * scale,
                COLOR_STAR_SILVER, alpha, flare);
    }

    /**
     * Crisp, elongated geometric Diamond Equinox Slash:
     * - Snaps open horizontally into a razor-pointed diamond (<======>)
     * - Stays bright while subtly stretching wider and pinching cleanly shut top-to-bottom into a hair-thin white slit
     */
    private static void renderEquinoxCut(VertexConsumer stars, Vec3 camPos, Vec3 camRight,
                                         EquinoxCutVisual c, long now, float partial) {
        float age = now - c.startTick + partial;
        if (age < 0F || age >= EquinoxCutVisual.DURATION) return;

        float snapDur = 2.0F;
        float openT = Mth.clamp(age / snapDur, 0F, 1F);
        float pinchT = age <= snapDur ? 0F : Mth.clamp((age - snapDur) / (EquinoxCutVisual.DURATION - snapDur), 0F, 1F);

        // Explosive horizontal whip-out, continuing to stretch slightly as the diamond pinches shut
        float horizScale = (0.28F + 0.72F * easeOutCubic(openT)) * (1.0F + 0.18F * easeOutCubic(pinchT));
        // Instant vertical pop, followed by crisp top-and-bottom pinch down to a razor-thin line
        float popV = 0.45F + 0.55F * easeOutCubic(Mth.clamp(age / 1.4F, 0F, 1F));
        float invPinch = 1F - pinchT;
        float outerV = popV * (float) Math.pow(invPinch, 2.35);
        float midV = popV * (float) Math.pow(invPinch, 2.15);
        float coreV = popV * (float) Math.pow(invPinch, 1.85);
        // Keep luminosity crisp throughout the pinch so the narrowing slit reads cleanly before blinking out
        float alpha = Mth.clamp(1F - (float) Math.pow(pinchT, 2.3), 0F, 1F);
        if (alpha <= 0.015F) return;

        Vec3 center = resolveInterpolatedCenter(c.targetId, c.anchor, partial).subtract(camPos);
        Vec3 horiz = horizontalRight(center, camRight);
        Vec3 up = new Vec3(0, 1, 0);

        int glow = FastColor.ARGB32.lerp(0.38F, c.mobColor, COLOR_LIBRA_THEME);
        int midTint = FastColor.ARGB32.lerp(0.52F, glow, COLOR_MOON_WHITE);

        double halfLen = (3.85 + Math.min(c.ratio, 1.5) * 1.35) * c.scale * horizScale;
        double outerH = 0.56 * c.scale * outerV;
        double midH = 0.28 * c.scale * midV;
        double coreH = 0.14 * c.scale * coreV;

        if (outerH > 0.002) {
            drawDiamondSlash(stars, center, horiz, up, halfLen, outerH, glow, alpha * 0.62F, 0.0F);
        }
        if (midH > 0.002) {
            drawDiamondSlash(stars, center, horiz, up, halfLen * 0.96, midH, midTint, alpha * 0.86F, alpha * 0.18F);
        }
        if (coreH > 0.001) {
            drawDiamondSlash(stars, center, horiz, up, halfLen * 1.06, coreH, COLOR_MOON_WHITE, alpha, alpha * 0.42F);
        }
    }

    private static void drawDiamondSlash(VertexConsumer vc, Vec3 center, Vec3 horiz, Vec3 up,
                                         double halfLen, double halfH, int rgb,
                                         float centerAlpha, float edgeAlpha) {
        Vec3 left = center.subtract(horiz.scale(halfLen));
        Vec3 right = center.add(horiz.scale(halfLen));
        Vec3 top = center.add(up.scale(halfH));
        Vec3 bot = center.subtract(up.scale(halfH));

        int cCenter = color(rgb, centerAlpha);
        int cTip = color(rgb, 0F);
        int cPeak = color(rgb, edgeAlpha);

        addTri(vc, center, left, top, cCenter, cTip, cPeak);
        addTri(vc, center, top, right, cCenter, cPeak, cTip);
        addTri(vc, center, right, bot, cCenter, cTip, cPeak);
        addTri(vc, center, bot, left, cCenter, cPeak, cTip);
    }

    private static void addTri(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        vc.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(ca);
        vc.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(cb);
        vc.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(cc);
    }

    private static Vec3 libraFulcrumPos(Vec3 canopyCenter, double spin) {
        double gridScale = LIBRA_WORLD_SPAN / BaseConstellation.STAR_GRID_WIDTH_HEIGHT;
        double halfGrid = BaseConstellation.STAR_GRID_WIDTH_HEIGHT * 0.5;
        double lx = (16 - halfGrid) * gridScale;
        double lz = (12 - halfGrid) * gridScale;
        double cosS = Math.cos(spin);
        double sinS = Math.sin(spin);
        return canopyCenter.add(lx * cosS - lz * sinS, 0.0, lx * sinS + lz * cosS);
    }

    private static Vec3 constellationStarPos(Vec3 center, StarLocation star, double halfGrid, double scale,
                                             double cosS, double sinS) {
        double lx = (star.x() - halfGrid) * scale;
        double lz = (star.y() - halfGrid) * scale;
        double rx = lx * cosS - lz * sinS;
        double rz = lx * sinS + lz * cosS;
        return center.add(rx, 0.0, rz);
    }

    private static void drawFeatheredDiskRing(VertexConsumer starLines, Vec3 center,
                                              double radius, double halfWidth, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            Vec3 n0 = new Vec3(RING_COS[i], 0, RING_SIN[i]);
            Vec3 n1 = new Vec3(RING_COS[i + 1], 0, RING_SIN[i + 1]);
            Vec3 p0 = center.add(n0.scale(radius));
            Vec3 p1 = center.add(n1.scale(radius));
            drawFeatheredQuad(starLines, p0, p1, n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    private static void drawFeatheredQuad(VertexConsumer vc, Vec3 start, Vec3 end,
                                          Vec3 startSide, Vec3 endSide, int rgb, float aStart, float aEnd) {
        int c0 = color(rgb, aStart);
        int c1 = color(rgb, aEnd);
        Vec3 p0 = start.subtract(startSide);
        Vec3 p1 = start.add(startSide);
        Vec3 p2 = end.add(endSide);
        Vec3 p3 = end.subtract(endSide);
        vc.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setUv(0F, 0F).setColor(c0);
        vc.addVertex((float) p1.x, (float) p1.y, (float) p1.z).setUv(0F, 1F).setColor(c0);
        vc.addVertex((float) p2.x, (float) p2.y, (float) p2.z).setUv(1F, 1F).setColor(c1);
        vc.addVertex((float) p3.x, (float) p3.y, (float) p3.z).setUv(1F, 0F).setColor(c1);
    }

    private static void drawArcTrail(VertexConsumer ribbons, Vec3 center, Vec3 horiz, Vec3 up,
                                     double radius, float fromAngle, float toAngle, int side,
                                     int rgb, float alpha, double width) {
        int steps = 12;
        Vec3 prev = null;
        Vec3 prevNormal = null;
        float prevAlpha = 0F;
        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps;
            float a = Mth.lerp(u, fromAngle, toAngle);
            Vec3 dir = horiz.scale(Math.cos(a) * side).add(up.scale(-Math.sin(a) * side));
            Vec3 pt = center.add(dir.scale(radius));
            float aNow = alpha * u * u;
            if (prev != null) {
                StarRainTrail.strip(ribbons, prev, pt, prevNormal.scale(width * u), dir.scale(width * u),
                        rgb, prevAlpha, aNow);
            }
            prev = pt;
            prevNormal = dir;
            prevAlpha = aNow;
        }
    }

    private static void spawnCutSparks(Vec3 center, double scale, int mobColor) {
        if (effectLevel == null) return;
        var random = effectLevel.random;
        ColorWrapper mobFx = ColorWrapper.opaque(mobColor);
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 toCenter = center.subtract(cam.getPosition());
        Vec3 shearAxis = horizontalRight(toCenter, new Vec3(1, 0, 0));

        double clampedScale = Math.min(2.4, scale);
        double wakeSpan = 2.4 * clampedScale;

        // 1. Shimmering starlight wake spawned right along the horizontal slash line
        int wakeCount = (int) Mth.clamp(14 + scale * 6, 14, 28);
        for (int i = 0; i < wakeCount; i++) {
            double along = (random.nextDouble() * 2.0 - 1.0) * wakeSpan;
            double px = center.x + shearAxis.x * along;
            double py = center.y + (random.nextDouble() - 0.5) * 0.24 * clampedScale;
            double pz = center.z + shearAxis.z * along;
            double driftOut = Math.signum(along) * (0.03 + random.nextDouble() * 0.06);
            double vx = shearAxis.x * driftOut + (random.nextDouble() - 0.5) * 0.03;
            double vz = shearAxis.z * driftOut + (random.nextDouble() - 0.5) * 0.03;
            double vy = (random.nextDouble() - 0.35) * 0.05;
            ColorWrapper tint = (i % 3 == 0) ? FX_WHITE : (i % 3 == 1 ? mobFx : FX_LIBRA);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(px, py, pz))
                    .setScale(0.16F + random.nextFloat() * 0.20F)
                    .setAlpha(0.92F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(vx, vy, vz))
                    .setMaxAge(12 + random.nextInt(12));
        }

        // 2. Brisk horizontal shear sparks whipping outward from center + gentle rising stardust
        int burstCount = (int) Mth.clamp(18 + scale * 8, 18, 34);
        for (int i = 0; i < burstCount; i++) {
            double vx;
            double vy;
            double vz;
            if (i < burstCount * 2 / 3) {
                double sign = (i % 2 == 0) ? 1.0 : -1.0;
                double speed = (0.14 + random.nextDouble() * 0.26) * clampedScale;
                double jitter = (random.nextDouble() - 0.5) * 0.06;
                vx = shearAxis.x * sign * speed + (-shearAxis.z) * jitter;
                vz = shearAxis.z * sign * speed + shearAxis.x * jitter;
                vy = (random.nextDouble() - 0.5) * 0.04;
            } else {
                double angle = random.nextDouble() * Math.TAU;
                double speed = (0.04 + random.nextDouble() * 0.11) * clampedScale;
                vx = Math.cos(angle) * speed;
                vz = Math.sin(angle) * speed;
                vy = 0.03 + random.nextDouble() * 0.08;
            }
            ColorWrapper tint = (i % 3 == 0) ? FX_WHITE : (i % 3 == 1 ? mobFx : FX_LIBRA);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(center.x, center.y, center.z))
                    .setScale(0.20F + random.nextFloat() * 0.22F)
                    .setAlpha(0.90F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(vx, vy, vz))
                    .setMaxAge(14 + random.nextInt(12));
        }
    }

    private static double unifiedDebt(LibraDebt state, LivingEntity entity) {
        double individual = state.entityDebt(entity.getUUID());
        if (individual > 1.0E-5) return individual;
        if (entity instanceof Player) return 0.0;
        return state.speciesDebt(entity.getType());
    }

    private static Vec3 projectOffsetToDisk(double dx, double dz) {
        double dist = Math.hypot(dx, dz);
        if (dist <= DISK_PROJECTION_RADIUS || dist < 1.0E-4) {
            return new Vec3(dx, 0.0, dz);
        }
        double scale = DISK_PROJECTION_RADIUS / dist;
        return new Vec3(dx * scale, 0.0, dz * scale);
    }

    private static int resolveEntityStarColor(int entityId) {
        if (effectLevel != null && entityId >= 0) {
            Entity e = effectLevel.getEntity(entityId);
            if (e != null) {
                return EntityTexturePalette.starColorFor(e);
            }
        }
        return COLOR_LIBRA_THEME;
    }

    private static FieldStar[] buildFieldStars() {
        Random rng = new Random(0x4C4942524132L);
        FieldStar[] arr = new FieldStar[FIELD_STAR_COUNT];
        int[] palette = {
                0xFFFFFF,
                0xF4F9FF,
                0xFFFBF0,
                0xF3EEFF,
                0xE6F2FF,
                0xFBF3E0
        };
        double innerSq = LIBRA_CLEAR_RADIUS * LIBRA_CLEAR_RADIUS;
        double outerSq = (DISK_OUTER_RADIUS - 0.55) * (DISK_OUTER_RADIUS - 0.55);
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));

        for (int i = 0; i < FIELD_STAR_COUNT; i++) {
            double u = (i + 0.5 + (rng.nextDouble() - 0.5) * 0.72) / FIELD_STAR_COUNT;
            double r = Math.sqrt(Mth.lerp(Mth.clamp(u, 0.005, 0.995), innerSq, outerSq));
            double theta = i * goldenAngle + (rng.nextDouble() - 0.5) * 0.52;
            double x = Math.cos(theta) * r;
            double z = Math.sin(theta) * r;
            double yOff = (rng.nextDouble() - 0.5) * 0.24;
            boolean bright = rng.nextDouble() < 0.15;
            double size = bright ? (0.068 + rng.nextDouble() * 0.026) : (0.028 + rng.nextDouble() * 0.028);
            int color = palette[rng.nextInt(palette.length)];
            float phase = rng.nextFloat() * Mth.TWO_PI;
            float speed = 0.030F + rng.nextFloat() * 0.068F;
            arr[i] = new FieldStar(x, yOff, z, size, color, phase, speed, bright);
        }
        return arr;
    }

    private static int[][] buildFieldWhispers(FieldStar[] stars) {
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < stars.length && pairs.size() < 22; i++) {
            if (!stars[i].bright) continue;
            int best = -1;
            double bestDistSq = 15.0;
            for (int j = i + 1; j < stars.length; j++) {
                double dx = stars[i].x - stars[j].x;
                double dz = stars[i].z - stars[j].z;
                double dSq = dx * dx + dz * dz;
                if (dSq > 2.4 && dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = j;
                }
            }
            if (best >= 0) {
                pairs.add(new int[]{i, best});
            }
        }
        return pairs.toArray(new int[0][]);
    }

    private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 right) {
        double lenSqr = tangent.lengthSqr();
        if (lenSqr < 1.0E-8) return right;
        Vec3 direction = tangent.scale(1.0 / Math.sqrt(lenSqr));
        Vec3 side = direction.cross(point);
        double sideSqr = side.lengthSqr();
        if (sideSqr > 1.0E-6) return side.scale(1.0 / Math.sqrt(sideSqr));
        Vec3 fallback = right.subtract(direction.scale(right.dot(direction)));
        return fallback.lengthSqr() > 1.0E-6 ? fallback.normalize() : right;
    }

    private static Vec3 resolveEntityCenter(int entityId, Vec3 fallback) {
        if (effectLevel != null && entityId >= 0) {
            Entity e = effectLevel.getEntity(entityId);
            if (e != null && e.isAlive()) {
                return e.getBoundingBox().getCenter();
            }
        }
        return fallback;
    }

    private static Vec3 resolveInterpolatedCenter(int entityId, Vec3 fallback, float partial) {
        if (effectLevel != null && entityId >= 0) {
            Entity e = effectLevel.getEntity(entityId);
            if (e != null && e.isAlive()) {
                return e.getPosition(partial).add(0, e.getBbHeight() * 0.5, 0);
            }
        }
        return fallback;
    }

    private static double resolveEntityScale(int entityId) {
        if (effectLevel != null && entityId >= 0) {
            Entity e = effectLevel.getEntity(entityId);
            if (e != null) {
                return Mth.clamp(Math.max(e.getBbWidth(), e.getBbHeight() * 0.62), 0.9, 3.8);
            }
        }
        return 1.0;
    }

    private static Vec3 horizontalRight(Vec3 toPoint, Vec3 fallbackRight) {
        Vec3 flat = new Vec3(-toPoint.z, 0, toPoint.x);
        if (flat.lengthSqr() < 1.0E-6) {
            Vec3 r = new Vec3(fallbackRight.x, 0, fallbackRight.z);
            return r.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : r.normalize();
        }
        return flat.normalize();
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float t) {
        float inv = 1F - t;
        return a.scale(inv * inv).add(b.scale(2F * inv * t)).add(c.scale(t * t));
    }

    private static float easeInCubic(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * t;
    }

    private static float easeOutCubic(float t) {
        float inv = 1F - Mth.clamp(t, 0F, 1F);
        return 1F - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t < 0.5F ? 4F * t * t * t : 1F - (float) Math.pow(-2F * t + 2F, 3) * 0.5F;
    }

    private static int color(int rgb, float alpha) {
        return Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }

    private record FieldStar(double x, double yOffset, double z, double size, int color,
                             float phase, float twinkleSpeed, boolean bright) {}

    private static final class JudgmentVisual {
        private final int targetId;
        private Vec3 anchor;
        private final float ratio;
        private final int mobColor;
        private final long startTick;
        private final int delay;

        private JudgmentVisual(int targetId, Vec3 anchor, float ratio, int mobColor,
                               long startTick, int delay) {
            this.targetId = targetId;
            this.anchor = anchor;
            this.ratio = ratio;
            this.mobColor = mobColor;
            this.startTick = startTick;
            this.delay = delay;
        }

        private void updateAnchor() {
            this.anchor = resolveEntityCenter(targetId, anchor);
        }
    }

    private static final class EquinoxCutVisual {
        private static final int DURATION = 16;
        private final int targetId;
        private Vec3 anchor;
        private final float ratio;
        private final int mobColor;
        private final double scale;
        private final long startTick;

        private EquinoxCutVisual(int targetId, Vec3 anchor, float ratio, int mobColor, double scale, long startTick) {
            this.targetId = targetId;
            this.anchor = anchor;
            this.ratio = ratio;
            this.mobColor = mobColor;
            this.scale = scale;
            this.startTick = startTick;
        }

        private void updateAnchor() {
            this.anchor = resolveEntityCenter(targetId, anchor);
        }
    }

    private static final class WeighSurgeVisual {
        private final int attackerId;
        private Vec3 anchor;
        private final float ratio;
        private final int mobColor;
        private final long startTick;
        private final int duration;
        private final double launchAngle;
        private final double launchRadius;
        private final double launchLift;
        private final float ctrlBias;

        private WeighSurgeVisual(int attackerId, Vec3 anchor, float ratio, int mobColor, long startTick, int duration,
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

        private void updateAnchor() {
            this.anchor = resolveEntityCenter(attackerId, anchor);
        }
    }

    /** Compact 4-triangle feathered diamond star for background disk starfield (TRIANGLES mode). */
    private static void drawCompactFieldStar(VertexConsumer vc, Vec3 center, Vec3 right, Vec3 up,
                                             double radius, int rgb, float alpha) {
        if (alpha <= 0.01F || radius <= 1.0E-4) return;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int coreCol = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                Math.min(255, r + 55), Math.min(255, g + 55), Math.min(255, b + 55));
        int edgeCol = FastColor.ARGB32.color(0, r, g, b);
        float cx = (float) center.x, cy = (float) center.y, cz = (float) center.z;
        float rx = (float) (right.x * radius), ry = (float) (right.y * radius), rz = (float) (right.z * radius);
        float ux = (float) (up.x * radius), uy = (float) (up.y * radius), uz = (float) (up.z * radius);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);
        vc.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);
        vc.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);
        vc.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);
        vc.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);
    }

    private record KarmaAscentVisual(int ownerId, Vec3 fromPos, int mobColor, long startTick, int duration,
                                     double launchAngle, double launchRadius, double launchLift, float ctrlBias) {}

    private record DiskRippleVisual(double offsetX, double offsetZ, long startTick, int duration,
                                    int color, double maxRadius) {}

    private record InnocentVisual(int targetId, Vec3 anchor, long startTick, int duration) {}

    private static final class GrandCanopyVisual {
        private final int ownerId;
        private Vec3 anchor;
        private final long startTick;
        private long lastSyncTick;
        private List<Integer> linkedIds = List.of();
        private long verdictTick = -1L;
        private int verdictDuration = 26;

        private GrandCanopyVisual(int ownerId, Vec3 anchor, long startTick) {
            this.ownerId = ownerId;
            this.anchor = anchor;
            this.startTick = startTick;
            this.lastSyncTick = startTick;
        }
    }
}
