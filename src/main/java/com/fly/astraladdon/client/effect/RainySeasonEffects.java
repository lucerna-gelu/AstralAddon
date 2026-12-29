package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.event.handler.RainySeasonInputHandler;
import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.client.render.TargetLockStar;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.entity.RainySeasonStarProjectile;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundBindingsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.RainySeasonEffect;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class RainySeasonEffects {
    private static final int COLOR_ICE_BLUE = 0x8BE8FF;
    private static final int COLOR_MOON_WHITE = 0xF4FAFF;
    private static final int COLOR_INDIGO = 0x9B8BFF;
    private static final int COLOR_STAR_GOLD = 0xFFE58F;

    private static final ColorWrapper FX_ICE_BLUE = ColorWrapper.of(139, 232, 255);
    private static final ColorWrapper FX_STAR_GOLD = ColorWrapper.of(255, 230, 145);
    private static final ColorWrapper FX_CORE_WHITE = ColorWrapper.of(246, 251, 255);

    private static final int MAX_STARS = 480;
    private static final int MAX_SPARKS = 460;
    private static final int MAX_RIPPLES = 160;
    private static final int MAX_INDOOR_SCAN_DEPTH = 48;
    private static final int WAVE_SEGMENTS = 72;
    private static final int RIPPLE_SEGMENTS = 24;
    private static final double[] WAVE_COS = new double[WAVE_SEGMENTS];
    private static final double[] WAVE_SIN = new double[WAVE_SEGMENTS];
    private static final double[] RIPPLE_COS = new double[RIPPLE_SEGMENTS];
    private static final double[] RIPPLE_SIN = new double[RIPPLE_SEGMENTS];
    private static final RingTrig UMBRELLA_TRIG = new RingTrig(
            Mth.clamp((int) Math.ceil(Math.TAU * RainySeasonCombat.RAIN_RADIUS * 2.0), 48, 256));
    private static final RingTrig DOWNPOUR_TRIG = new RingTrig(
            Mth.clamp((int) Math.ceil(Math.TAU * RainySeasonCombat.DOWNPOUR_RADIUS * 2.0), 48, 256));
    private static final Vec3 UMBRELLA_DIR = new Vec3(0.06, -1.0, 0.03).normalize();
    private static final Vec3 DOWNPOUR_DIR = new Vec3(0.09, -1.0, 0.045).normalize();

    private static final RenderType STARS = PixelStar.renderType("rainy_season_stars", false, PixelStar.TEXTURE,
            Blending.ADDITIVE_ALPHA);
    private static final RenderType IMPACT_GLYPH = PixelStar.renderType("rainy_season_impact_glyph", false,
            StellarManaSky.FOUR_POINT_STAR, Blending.ADDITIVE_ALPHA);

    private static ClientLevel effectLevel;
    private static final Map<Integer, RainFieldState> UMBRELLA_FIELDS = new HashMap<>();
    private static final Map<Integer, RainFieldState> DOWNPOUR_FIELDS = new HashMap<>();
    private static final Map<Integer, Long> ENTITY_NEXT_STAR = new HashMap<>();
    private static final List<FallingStar> STARS_FALLING = new ArrayList<>();
    private static final List<GroundRipple> RIPPLES = new ArrayList<>();
    private static final List<ImpactWave> IMPACT_WAVES = new ArrayList<>();
    private static final List<ImpactFlash> IMPACT_FLASHES = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final Map<Integer, ClientSoundsAA.TrackingSound> STAR_FALL_SOUNDS = new HashMap<>();
    private static final List<ClientSoundsAA.TrackingSound> RAIN_LOOP_SOUNDS = new ArrayList<>();
    private static long nextRainLayerTick = Long.MIN_VALUE;
    private static Vec3 rainLoopAnchor = Vec3.ZERO;

    private static final BlockPos.MutableBlockPos SCRATCH_POS = new BlockPos.MutableBlockPos();
    private static final double[] WAVE_GROUND_SCRATCH = new double[WAVE_SEGMENTS];

    static {
        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            double angle = i * Math.TAU / WAVE_SEGMENTS;
            WAVE_COS[i] = Math.cos(angle);
            WAVE_SIN[i] = Math.sin(angle);
        }
        for (int i = 0; i < RIPPLE_SEGMENTS; i++) {
            double angle = i * Math.TAU / RIPPLE_SEGMENTS;
            RIPPLE_COS[i] = Math.cos(angle);
            RIPPLE_SIN[i] = Math.sin(angle);
        }
    }

    private RainySeasonEffects() {}

    public static void clear() {
        useLevel(null);
    }

    public static boolean isUmbrellaOpen(int playerId) {
        return UMBRELLA_FIELDS.containsKey(playerId);
    }

    public static void handle(RainySeasonEffect effect) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;
        long now = effectLevel.getGameTime();

        switch (effect.kind()) {
            case UMBRELLA_FIELD -> {
                if (effect.trackedEntityId() == RainySeasonEffect.ENDED) {
                    UMBRELLA_FIELDS.remove(effect.sourceId());
                    return;
                }
                var field = UMBRELLA_FIELDS.computeIfAbsent(effect.sourceId(),
                        id -> new RainFieldState(false, RainySeasonCombat.RAIN_RADIUS, RainySeasonCombat.RAIN_MAX_Y,
                                effect.anchor(), now));
                field.trackedEntityId = effect.trackedEntityId();
                field.anchor = effect.anchor();
                field.lastSyncTick = now;
            }
            case DOWNPOUR_FIELD -> {
                if (effect.trackedEntityId() == RainySeasonEffect.ENDED) {
                    DOWNPOUR_FIELDS.remove(effect.sourceId());
                    return;
                }
                var field = DOWNPOUR_FIELDS.computeIfAbsent(effect.sourceId(),
                        id -> new RainFieldState(true, RainySeasonCombat.DOWNPOUR_RADIUS, RainySeasonCombat.DOWNPOUR_MAX_Y,
                                effect.anchor(), now));
                field.trackedEntityId = effect.trackedEntityId();
                field.anchor = effect.anchor();
                field.lastSyncTick = now;
            }
            case STAR_IMPACT -> spawnStarImpact(effectLevel, effect.anchor());
        }
    }

    /** Called by the falling-star renderer once per tick to shed glitter along its tail. */
    public static void ensureFallingStarSound(RainySeasonStarProjectile star) {
        if (!SoundsAA.isClientEnabled() || star.isRemoved() || !star.isAlive()) return;
        int id = star.getId();
        var existing = STAR_FALL_SOUNDS.get(id);
        if (existing != null && !existing.isStopped()) return;
        var sound = ClientSoundsAA.startTracking(
                SoundsAA.RAINY_SEASON_STAR_FALL.get(),
                star::position,
                false, 0.84F, 1.0F, 3, 3,
                () -> star.isAlive() && !star.isRemoved());
        if (sound != null) {
            STAR_FALL_SOUNDS.put(id, sound);
        }
    }

    public static void spawnFallingStarSparkles(Level level, Collection<Vec3> trail) {
        if (!(level instanceof ClientLevel) || SPARKS.size() >= MAX_SPARKS) return;
        RandomSource random = level.random;
        int i = 0;
        for (Vec3 p : trail) {
            if (i++ > 8) break;
            if (random.nextFloat() > 0.55F) continue;
            Vec3 jitter = new Vec3((random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.6,
                    (random.nextDouble() - 0.5) * 0.6);
            Vec3 drift = new Vec3((random.nextDouble() - 0.5) * 0.03, 0.01 + random.nextDouble() * 0.02,
                    (random.nextDouble() - 0.5) * 0.03);
            SPARKS.add(new Spark(p.add(jitter), drift, 0F, 14 + random.nextInt(10),
                    random.nextBoolean() ? COLOR_STAR_GOLD : COLOR_MOON_WHITE, 0.09F + random.nextFloat() * 0.06F));
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null || client.isPaused()) return;

        long now = effectLevel.getGameTime();
        RandomSource random = effectLevel.random;

        UMBRELLA_FIELDS.values().removeIf(field -> now - field.lastSyncTick > 8);
        DOWNPOUR_FIELDS.values().removeIf(field -> now - field.lastSyncTick > 8);
        STAR_FALL_SOUNDS.values().removeIf(ClientSoundsAA.TrackingSound::isStopped);
        syncRainLoopSound(client.player);
        if (now % 40 == 0) {
            ENTITY_NEXT_STAR.values().removeIf(next -> now - next > 60);
        }

        boolean needLiving = !UMBRELLA_FIELDS.isEmpty() || !DOWNPOUR_FIELDS.isEmpty() || !STARS_FALLING.isEmpty();
        List<LivingEntity> livingEntities = needLiving ? collectLivingEntities(effectLevel, client.player) : List.of();

        for (var field : UMBRELLA_FIELDS.values()) {
            field.updateAnchor(effectLevel);
            double topY = field.effectiveTopY(effectLevel, field.anchor);
            int biased = spawnBiasedStars(effectLevel, random, field, topY, livingEntities, client.player, now, 3);
            spawnFieldStars(effectLevel, random, field, topY, Math.max(2, 8 - biased));
            spawnGroundGlowField(effectLevel, random, field, topY, 8);
        }
        for (var field : DOWNPOUR_FIELDS.values()) {
            field.updateAnchor(effectLevel);
            double topY = field.effectiveTopY(effectLevel, field.anchor);
            int biased = spawnBiasedStars(effectLevel, random, field, topY, livingEntities, client.player, now, 3);
            spawnFieldStars(effectLevel, random, field, topY, Math.max(2, 6 - biased));
            spawnGroundGlowField(effectLevel, random, field, topY, 5);
        }

        List<AABB> livingBoxes = STARS_FALLING.isEmpty() ? List.of() : toCollisionBoxes(livingEntities);

        var starIter = STARS_FALLING.iterator();
        while (starIter.hasNext()) {
            var star = starIter.next();
            star.prevPos = star.pos;
            star.pos = star.pos.add(star.velocity);
            star.age++;

            Vec3 entityHit = firstEntityHit(star.prevPos, star.pos, livingBoxes);
            if (entityHit != null) {
                landOnEntity(random, entityHit, star.color);
                starIter.remove();
            } else if (star.pos.y <= star.stopY || star.age >= star.maxAge) {
                landOnGround(random, star);
                starIter.remove();
            }
        }

        RIPPLES.removeIf(ripple -> ++ripple.age >= ripple.maxAge);
        IMPACT_WAVES.removeIf(wave -> ++wave.age >= wave.maxAge);
        IMPACT_FLASHES.removeIf(flash -> ++flash.age >= flash.maxAge);

        var sparkIter = SPARKS.iterator();
        while (sparkIter.hasNext()) {
            var spark = sparkIter.next();
            spark.prevPos = spark.pos;
            spark.velocity = spark.velocity.add(0, -spark.gravity, 0).scale(0.93);
            spark.pos = spark.pos.add(spark.velocity);
            if (++spark.age >= spark.maxAge) sparkIter.remove();
        }
    }

    private static List<LivingEntity> collectLivingEntities(ClientLevel level, Player localPlayer) {
        double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (var field : UMBRELLA_FIELDS.values()) {
            double pad = field.radius + 2.5;
            minX = Math.min(minX, field.anchor.x - pad);
            maxX = Math.max(maxX, field.anchor.x + pad);
            minZ = Math.min(minZ, field.anchor.z - pad);
            maxZ = Math.max(maxZ, field.anchor.z + pad);
        }
        for (var field : DOWNPOUR_FIELDS.values()) {
            double pad = field.radius + 2.5;
            minX = Math.min(minX, field.anchor.x - pad);
            maxX = Math.max(maxX, field.anchor.x + pad);
            minZ = Math.min(minZ, field.anchor.z - pad);
            maxZ = Math.max(maxZ, field.anchor.z + pad);
        }
        boolean hasFieldBounds = minX <= maxX;
        var entities = new ArrayList<LivingEntity>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isSpectator()
                    || living instanceof ArmorStand) continue;
            if (living instanceof Player p && (UMBRELLA_FIELDS.containsKey(p.getId())
                    || (p.isUsingItem() && p.getUseItem().is(ItemsAA.RAINY_SEASON)))) continue;
            if (hasFieldBounds) {
                double ex = living.getX(), ez = living.getZ();
                if (ex < minX || ex > maxX || ez < minZ || ez > maxZ) continue;
            } else if (localPlayer != null && living.distanceToSqr(localPlayer) > 64 * 64) {
                continue;
            }
            entities.add(living);
        }
        return entities;
    }

    private static List<AABB> toCollisionBoxes(List<LivingEntity> entities) {
        if (entities.isEmpty()) return List.of();
        var boxes = new ArrayList<AABB>(entities.size());
        for (LivingEntity living : entities) {
            boxes.add(living.getBoundingBox().inflate(0.10));
        }
        return boxes;
    }

    private static Vec3 firstEntityHit(Vec3 from, Vec3 to, List<AABB> boxes) {
        if (boxes.isEmpty()) return null;
        Vec3 best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (AABB box : boxes) {
            if (box.contains(from)) return from;
            var hit = box.clip(from, to);
            if (hit.isPresent()) {
                double d = hit.get().distanceToSqr(from);
                if (d < bestDistSqr) {
                    bestDistSqr = d;
                    best = hit.get();
                }
            }
        }
        return best;
    }

    static void arrowHit(ClientLevel level, RandomSource random, Vec3 hitPos, int color) {
        useLevel(level);
        landOnEntity(random, hitPos, color);
        if (IMPACT_FLASHES.size() < MAX_RIPPLES) {
            IMPACT_FLASHES.add(new ImpactFlash(hitPos, 0.30, 0.60, 10, color, color, 0.012, 0.18));
        }
    }

    private static void landOnEntity(RandomSource random, Vec3 hitPos, int color) {
        if (SPARKS.size() < MAX_SPARKS) {
            SPARKS.add(new Spark(hitPos, Vec3.ZERO, 0F, 5, COLOR_MOON_WHITE, 0.20F, true));
            SPARKS.add(new Spark(hitPos, Vec3.ZERO, 0F, 6, color, 0.29F, true));
        }
        for (int i = 0; i < 5 && SPARKS.size() < MAX_SPARKS; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double h = 0.065 + random.nextDouble() * 0.075;
            Vec3 vel = new Vec3(Math.cos(angle) * h, 0.05 + random.nextDouble() * 0.08, Math.sin(angle) * h);
            SPARKS.add(new Spark(hitPos, vel, 0.015F, 8 + random.nextInt(5), color,
                    0.038F + random.nextFloat() * 0.020F));
        }
    }

    private static void landOnGround(RandomSource random, FallingStar star) {
        Vec3 hitPos = new Vec3(star.pos.x, star.stopY + 0.03, star.pos.z);
        if (RIPPLES.size() < MAX_RIPPLES) {
            RIPPLES.add(new GroundRipple(hitPos, 0.04F, 0.36F, 9, star.color));
        }
        if (random.nextFloat() < 0.25F) {
            spawnGroundGlowMote(hitPos.add(0, 0.03, 0), random, 0.14F, 0.14F, 26, 16);
        }
    }

    /** Vivid-Powder-inspired white ground light motes drifting gently upward across the field terrain. */
    private static void spawnGroundGlowField(ClientLevel level, RandomSource random, RainFieldState field,
                                             double topY, int count) {
        Vec3 center = field.anchor;
        for (int i = 0; i < count; i++) {
            double r = field.radius * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.TAU;
            double x = center.x + Math.cos(angle) * r;
            double z = center.z + Math.sin(angle) * r;
            double gy = fastGroundY(level, x, topY, z, SCRATCH_POS);
            if (Double.isNaN(gy)) continue;
            spawnGroundGlowMote(new Vec3(x, gy + 0.06, z), random, 0.16F, 0.20F, 30, 22);
        }
    }

    private static void spawnGroundGlowMote(Vec3 pos, RandomSource random,
                                            float minScale, float scaleRange, int baseAge, int ageRange) {
        float scale = minScale + random.nextFloat() * scaleRange;
        double lift = 0.0006 + random.nextDouble() * 0.0003;
        int age = baseAge + random.nextInt(ageRange);
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        Vector3 at = new Vector3(pos);
        particles.spawn(at)
                .setScale(scale)
                .setAlpha(0.75F)
                .color(FXColorFunction.constant(FX_CORE_WHITE))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setGravity(Vector3.y(lift))
                .setMaxAge(age);
        particles.spawn(at.copy())
                .setScale(scale * 0.36F)
                .setAlpha(0.85F)
                .color(FXColorFunction.WHITE)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setGravity(Vector3.y(lift))
                .setMaxAge(age);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (effectLevel == null) return;

        int lockId = RainySeasonInputHandler.lockedTargetId();
        boolean hasWorldFx = !UMBRELLA_FIELDS.isEmpty() || !DOWNPOUR_FIELDS.isEmpty()
                || !STARS_FALLING.isEmpty() || !RIPPLES.isEmpty() || !SPARKS.isEmpty()
                || !IMPACT_WAVES.isEmpty() || !IMPACT_FLASHES.isEmpty();
        if (!hasWorldFx && lockId < 0) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        Vec3 cameraRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 cameraUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        var buffers = client.renderBuffers().bufferSource();

        if (hasWorldFx) {
            var geom = buffers.getBuffer(StarRainTrail.GEOMETRY);
            for (var field : UMBRELLA_FIELDS.values()) renderGroundRing(geom, camPos, field, partial);
            for (var field : DOWNPOUR_FIELDS.values()) renderGroundRing(geom, camPos, field, partial);
            for (var wave : IMPACT_WAVES) renderImpactWave(geom, camPos, wave, partial);
            for (var ripple : RIPPLES) renderRipple(geom, camPos, ripple, partial);
            for (var star : STARS_FALLING) renderStarTail(geom, camPos, cameraRight, star, partial);
            buffers.endBatch(StarRainTrail.GEOMETRY);

            var starBuf = buffers.getBuffer(STARS);
            for (var star : STARS_FALLING) {
                double px = Mth.lerp(partial, star.prevPos.x, star.pos.x) - camPos.x;
                double py = Mth.lerp(partial, star.prevPos.y, star.pos.y) - camPos.y;
                double pz = Mth.lerp(partial, star.prevPos.z, star.pos.z) - camPos.z;
                float fadeIn = Mth.clamp((star.age + partial) / 2F, 0F, 1F);
                double vx = star.velocity.dot(cameraRight);
                double vy = star.velocity.dot(cameraUp);
                float rot = (vx * vx + vy * vy) > 1.0E-6 ? (float) Math.atan2(vy, vx) : 0F;
                int alpha = Math.round(245 * fadeIn);
                PixelStar.draw(starBuf, cameraRight, cameraUp, px, py, pz, star.radius * 1.55F,
                        (Math.round(alpha * 0.58F) << 24) | star.color, 1F, rot);
                PixelStar.draw(starBuf, cameraRight, cameraUp, px, py, pz, star.radius,
                        (alpha << 24) | 0xFFFFFF, 1F, rot);
            }
            for (var spark : SPARKS) {
                float p = (spark.age + partial) / spark.maxAge;
                float fade = 1F - p;
                float radius = spark.flash ? spark.radius * (0.45F + 0.75F * (1F - (1F - p) * (1F - p))) * fade
                        : spark.radius * (0.45F + 0.55F * fade);
                int alpha = Math.round(235 * fade * (spark.flash ? 1F : fade));
                if (alpha > 6 && radius > 0.004F) {
                    double px = Mth.lerp(partial, spark.prevPos.x, spark.pos.x) - camPos.x;
                    double py = Mth.lerp(partial, spark.prevPos.y, spark.pos.y) - camPos.y;
                    double pz = Mth.lerp(partial, spark.prevPos.z, spark.pos.z) - camPos.z;
                    float rot = spark.flash ? 0F : (float) Math.atan2(spark.velocity.dot(cameraUp), spark.velocity.dot(cameraRight));
                    PixelStar.draw(starBuf, cameraRight, cameraUp, px, py, pz, radius, (alpha << 24) | spark.color, 1F, rot);
                }
            }
            buffers.endBatch(STARS);

            if (!IMPACT_FLASHES.isEmpty()) {
                var glyphBuf = buffers.getBuffer(IMPACT_GLYPH);
                float uv = 2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR;
                for (var flash : IMPACT_FLASHES) {
                    float p = Mth.clamp((flash.age + partial) / flash.maxAge, 0F, 1F);
                    float expand = 1F - (1F - p) * (1F - p) * (1F - p);
                    float fade = (1F - p) * (1F - p);
                    Vec3 relative = flash.pos.subtract(camPos);
                    double distance = relative.length();
                    double radius = Mth.lerp(expand, flash.startRadius, flash.maxRadius);
                    radius *= Math.max(1.0, distance * flash.minAngularRadius / flash.maxRadius);
                    double viewBias = 1.0 - flash.viewBias / Math.max(distance, 0.9);
                    relative = relative.scale(viewBias);
                    radius *= viewBias;
                    int colorAlpha = Math.round(235 * fade);
                    int whiteAlpha = Math.round(255 * fade * (1F - p * 0.35F));
                    PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius,
                            (colorAlpha << 24) | flash.tint, uv, 0F);
                    PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius * 0.68,
                            (whiteAlpha << 24) | 0xFFFFFF, uv, 0F);
                    PixelStar.draw(glyphBuf, cameraRight, cameraUp, relative.x, relative.y, relative.z, radius * 0.55,
                            (Math.round(190 * fade) << 24) | flash.accent, uv, Mth.HALF_PI * 0.5F);
                }
                buffers.endBatch(IMPACT_GLYPH);
            }
        }

        if (lockId >= 0 && effectLevel.getEntity(lockId) instanceof LivingEntity locked && locked.isAlive()) {
            renderLucernaLockBlink(buffers, camera, locked, partial);
        }
    }

    private static void renderLucernaLockBlink(MultiBufferSource.BufferSource buffers, Camera camera, LivingEntity target,
                                               float partial) {
        float age = RainySeasonInputHandler.lockAge(partial);
        float total = RainySeasonCombat.LOCK_CHARGE_TICKS;
        float phase = 0.65F * age + (4.4F / (3F * total * total)) * age * age * age;
        float wave = 0.5F + 0.5F * Mth.cos(phase);
        float pulse = (float) Math.pow(wave, 1.2);
        TargetLockStar.render(buffers, camera, target, partial, pulse, COLOR_ICE_BLUE, 1.5F);
    }

    private static int spawnBiasedStars(ClientLevel level, RandomSource random, RainFieldState field,
                                        double topY, List<LivingEntity> livingEntities, Player localPlayer, long now, int maxPerTick) {
        if (livingEntities.isEmpty() || STARS_FALLING.size() >= MAX_STARS) return 0;
        Vec3 center = field.anchor;
        double radiusSqr = field.radius * field.radius;
        var ready = new ArrayList<LivingEntity>();
        for (LivingEntity living : livingEntities) {
            if (localPlayer != null && !RainySeasonCombat.canHit(localPlayer, living)) continue;
            if (living.getY() > topY) continue;
            double dx = living.getX() - center.x;
            double dz = living.getZ() - center.z;
            if (dx * dx + dz * dz > radiusSqr) continue;
            long nextTick = ENTITY_NEXT_STAR.getOrDefault(living.getId(), 0L);
            if (nextTick == 0L) {
                ENTITY_NEXT_STAR.put(living.getId(), now + random.nextInt(field.downpour ? 7 : 10));
                continue;
            }
            if (now >= nextTick) ready.add(living);
        }
        if (ready.isEmpty()) return 0;
        if (ready.size() > maxPerTick) Collections.shuffle(ready);

        Vec3 dir = field.downpour ? DOWNPOUR_DIR : UMBRELLA_DIR;
        int spawned = 0;
        for (int i = 0; i < ready.size() && spawned < maxPerTick && STARS_FALLING.size() < MAX_STARS; i++) {
            LivingEntity target = ready.get(i);
            int cooldown = field.downpour ? (3 + random.nextInt(7)) : (4 + random.nextInt(10));
            ENTITY_NEXT_STAR.put(target.getId(), now + cooldown);

            double speed = starSpeed(random, field.downpour);
            double fallDist = 6.5 + random.nextDouble() * 4.5;
            double flightTicks = fallDist / speed;

            Vec3 motion = target.position().subtract(target.xo, target.yo, target.zo);
            double leadFactor = 0.35 + random.nextDouble() * 0.55;
            double scatterR = (target.getBbWidth() * 0.5 + 0.52) * Math.sqrt(random.nextDouble());
            double scatterAngle = random.nextDouble() * Math.TAU;
            Vec3 aimPoint = target.getBoundingBox().getCenter()
                    .add(motion.x * flightTicks * leadFactor, 0, motion.z * flightTicks * leadFactor)
                    .add(Math.cos(scatterAngle) * scatterR,
                            (random.nextDouble() - 0.45) * target.getBbHeight() * 0.7,
                            Math.sin(scatterAngle) * scatterR);

            Vec3 idealSpawn = aimPoint.subtract(dir.scale(fallDist));
            var ceiling = level.clip(new ClipContext(aimPoint, idealSpawn, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            Vec3 spawn = ceiling.getType() == HitResult.Type.BLOCK ? ceiling.getLocation().add(0, -0.08, 0) : idealSpawn;
            if (spawn.y - aimPoint.y < 1.0) continue;

            double stopY = diagonalGroundY(level, spawn, dir);
            if (Double.isNaN(stopY)) stopY = target.getY() - 2.0;

            STARS_FALLING.add(new FallingStar(spawn, dir.scale(speed), stopY, 32,
                    pickColor(random, field.downpour), starRadius(random), starTailLength(random, field.downpour)));
            spawned++;
        }
        return spawned;
    }

    private static void spawnFieldStars(ClientLevel level, RandomSource random, RainFieldState field, double topY, int count) {
        if (STARS_FALLING.size() >= MAX_STARS) return;
        Vec3 center = field.anchor;
        Vec3 dir = field.downpour ? DOWNPOUR_DIR : UMBRELLA_DIR;
        for (int i = 0; i < count; i++) {
            double r = field.radius * Math.sqrt(random.nextDouble());
            double theta = random.nextDouble() * Math.TAU;
            double x = center.x + r * Math.cos(theta);
            double z = center.z + r * Math.sin(theta);

            double groundY = fastGroundY(level, x, topY, z, SCRATCH_POS);
            if (Double.isNaN(groundY)) continue;
            double fallDist = 6.5 + random.nextDouble() * 4.5;
            Vec3 bottom = new Vec3(x, groundY + 0.1, z);
            Vec3 idealSpawn = bottom.subtract(dir.scale(fallDist));
            if (idealSpawn.y > topY + 4.5) {
                idealSpawn = bottom.subtract(dir.scale(Math.max(0.8, (topY + 4.5 - bottom.y) / -dir.y)));
            }
            var ceiling = level.clip(new ClipContext(bottom, idealSpawn, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            Vec3 spawn = ceiling.getType() == HitResult.Type.BLOCK ? ceiling.getLocation().add(0, -0.08, 0) : idealSpawn;
            if (spawn.y - groundY < 0.8) continue;

            double stopY = diagonalGroundY(level, spawn, dir);
            if (Double.isNaN(stopY)) stopY = groundY;

            double speed = starSpeed(random, field.downpour);
            STARS_FALLING.add(new FallingStar(spawn, dir.scale(speed), stopY, 32,
                    pickColor(random, field.downpour), starRadius(random), starTailLength(random, field.downpour)));
        }
    }

    private static double diagonalGroundY(ClientLevel level, Vec3 spawn, Vec3 dir) {
        Vec3 end = spawn.add(dir.scale(26.0));
        var hit = level.clip(new ClipContext(spawn, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? Double.NaN : hit.getLocation().y;
    }

    private static double starSpeed(RandomSource random, boolean downpour) {
        return (downpour ? 0.72 : 0.62) + random.nextDouble() * 0.18;
    }

    private static float starRadius(RandomSource random) {
        return 0.056F + random.nextFloat() * 0.028F;
    }

    private static float starTailLength(RandomSource random, boolean downpour) {
        return (downpour ? 0.85F : 0.68F) + random.nextFloat() * 0.26F;
    }

    /**
     * Fast O(1) outdoor Heightmap + indoor vertical column scan so rings and waves can hug terrain smoothly every frame.
     * Returns NaN if topY itself lies inside solid terrain (truncating the ring cleanly against cliffs/walls).
     */
    private static double fastGroundY(ClientLevel level, double x, double topY, double z, BlockPos.MutableBlockPos cursor) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int topBlockY = Mth.floor(topY);
        int minY = level.getMinBuildHeight();
        if (topBlockY < minY) return Double.NaN;

        cursor.set(bx, topBlockY, bz);
        var topState = level.getBlockState(cursor);
        var topShape = topState.getCollisionShape(level, cursor);
        if (!topShape.isEmpty() && topBlockY + topShape.max(Direction.Axis.Y) >= topY - 0.05) {
            return Double.NaN;
        }

        int hmY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        if (hmY <= minY) return Double.NaN;
        if (hmY <= topBlockY + 1) {
            cursor.set(bx, hmY - 1, bz);
            var state = level.getBlockState(cursor);
            var shape = state.getCollisionShape(level, cursor);
            if (!shape.isEmpty()) return (hmY - 1) + shape.max(Direction.Axis.Y);
            if (!state.getFluidState().isEmpty()) return (hmY - 1) + state.getFluidState().getHeight(level, cursor);
            return hmY;
        }

        // Indoors / under overhang: walk straight down from topBlockY until first solid block or fluid (capped depth).
        int floorY = Math.max(minY, topBlockY - MAX_INDOOR_SCAN_DEPTH);
        for (int y = topBlockY; y >= floorY; y--) {
            cursor.set(bx, y, bz);
            var state = level.getBlockState(cursor);
            var shape = state.getCollisionShape(level, cursor);
            if (!shape.isEmpty()) return y + shape.max(Direction.Axis.Y);
            if (!state.getFluidState().isEmpty()) return y + state.getFluidState().getHeight(level, cursor);
        }
        return Double.NaN;
    }

    /**
     * Monumental 4-layer celestial impact matching the 10-block / 40-damage AoE blast:
     * 1) 3D volumetric terrain-hugging shockwave curtain sweeping all the way to 10 blocks (BottledStarsWave-inspired),
     * 2) Vertical sky-piercing starlight pillar flash (EffectTemplatesAS.LIGHT_BEAM),
     * 3) Blazing core orb + 8-point additive starburst + chasing ring,
     * 4) 72 ground-skimming radial starlight shards + 24 rising crater embers.
     */
    private static void spawnStarImpact(ClientLevel level, Vec3 point) {
        RandomSource random = level.random;
        double groundY = fastGroundY(level, point.x, point.y + 1.5, point.z, SCRATCH_POS);
        Vec3 ground = Double.isNaN(groundY) ? point : new Vec3(point.x, groundY + 0.04, point.z);

        // Layer 1: 3D volumetric starlight shockwave sweeping across the full 10-block AoE radius
        IMPACT_WAVES.add(new ImpactWave(ground, RainySeasonCombat.STAR_IMPACT_RADIUS, 11F, 24));
        // Secondary inner chasing shock ring
        if (RIPPLES.size() < MAX_RIPPLES) {
            RIPPLES.add(new GroundRipple(ground, 0.5F, (float) RainySeasonCombat.STAR_IMPACT_RADIUS * 0.72F, 16, COLOR_ICE_BLUE));
        }

        // Layer 2: Sky-piercing celestial pillar flash at the epicenter
        Vec3 beamTop = ground.add(0, 30.0, 0);
        var ceiling = level.clip(new ClipContext(ground.add(0, 0.5, 0), beamTop, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (ceiling.getType() == HitResult.Type.BLOCK) {
            beamTop = ceiling.getLocation();
        }
        spawnImpactPillar(ground, beamTop, 5.4, 2.8, FX_ICE_BLUE, 0.62F, 15);
        spawnImpactPillar(ground, beamTop, 3.2, 1.5, FX_STAR_GOLD, 0.86F, 13);
        spawnImpactPillar(ground, beamTop, 1.6, 0.7, ColorWrapper.WHITE, 1.0F, 11);

        // Layer 3: Blazing core orb flash (BottledStars-style) + expanding 8-point additive star glyph
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(ground.add(0, 0.85, 0)))
                .color(FXColorFunction.constant(FX_CORE_WHITE))
                .setScale(6.2F).setAlpha(1F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(9);
        particles.spawn(new Vector3(ground.add(0, 0.85, 0)))
                .color(FXColorFunction.constant(FX_STAR_GOLD))
                .setScale(8.8F).setAlpha(0.75F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(12);
        IMPACT_FLASHES.add(new ImpactFlash(point.add(0, 0.3, 0), 1.2, 5.6, 15, COLOR_STAR_GOLD, COLOR_ICE_BLUE, 0, 0));

        // Layer 4a: 72 radial high-velocity ground-skimming starlight shards sweeping across the 10-block blast zone
        double startAngle = random.nextDouble() * Math.TAU;
        Vec3 burstOrigin = ground.add(0, 0.35, 0);
        for (int i = 0; i < 72; i++) {
            double angle = startAngle + (i + random.nextDouble()) * Math.TAU / 72.0;
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 pos = burstOrigin.add(dir.scale(random.nextDouble() * 1.4));
            Vec3 motion = dir.scale(0.68 + random.nextDouble() * 0.92)
                    .add(0, 0.06 + random.nextDouble() * 0.28, 0);
            ColorWrapper tint = i % 3 == 0 ? FX_STAR_GOLD : (i % 3 == 1 ? ColorWrapper.WHITE : FX_ICE_BLUE);
            particles.spawn(new Vector3(pos))
                    .setScale(0.20F + random.nextFloat() * 0.36F).setAlpha(0.92F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(motion)).setGravity(Vector3.y(-0.026))
                    .setMaxAge(10 + random.nextInt(8));
        }

        // Layer 4b: Crisp radial 4-point star sparks + gentle rising star embers inside the 10-block crater
        for (int i = 0; i < 40 && SPARKS.size() < MAX_SPARKS + 60; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double speed = 0.24 + random.nextDouble() * 0.48;
            Vec3 vel = new Vec3(Math.cos(angle) * speed, 0.14 + random.nextDouble() * 0.34, Math.sin(angle) * speed);
            int color = i % 3 == 0 ? COLOR_STAR_GOLD : (i % 3 == 1 ? COLOR_MOON_WHITE : COLOR_ICE_BLUE);
            SPARKS.add(new Spark(point, vel, 0.022F, 14 + random.nextInt(10), color, 0.11F + random.nextFloat() * 0.07F));
        }
        for (int i = 0; i < 24 && SPARKS.size() < MAX_SPARKS + 84; i++) {
            double r = RainySeasonCombat.STAR_IMPACT_RADIUS * 0.85 * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.TAU;
            double ex = ground.x + Math.cos(angle) * r;
            double ez = ground.z + Math.sin(angle) * r;
            double ey = fastGroundY(level, ex, ground.y + 4.5, ez, SCRATCH_POS);
            if (Double.isNaN(ey)) ey = ground.y;
            Vec3 vel = new Vec3((random.nextDouble() - 0.5) * 0.03, 0.08 + random.nextDouble() * 0.12,
                    (random.nextDouble() - 0.5) * 0.03);
            int color = i % 2 == 0 ? COLOR_STAR_GOLD : COLOR_MOON_WHITE;
            SPARKS.add(new Spark(new Vec3(ex, ey + 0.15, ez), vel, -0.002F, 22 + random.nextInt(14), color,
                    0.075F + random.nextFloat() * 0.045F));
        }

        // Layer 4c: Vivid-Powder-style lingering white ground light field across the entire 10-block blast crater
        for (int i = 0; i < 56; i++) {
            double r = RainySeasonCombat.STAR_IMPACT_RADIUS * Math.sqrt(random.nextDouble());
            double angle = random.nextDouble() * Math.TAU;
            double ex = ground.x + Math.cos(angle) * r;
            double ez = ground.z + Math.sin(angle) * r;
            double ey = fastGroundY(level, ex, ground.y + 6.0, ez, SCRATCH_POS);
            if (Double.isNaN(ey)) ey = ground.y;
            spawnGroundGlowMote(new Vec3(ex, ey + 0.06, ez), random, 0.18F, 0.24F, 40, 30);
        }
    }

    private static void spawnImpactPillar(Vec3 foot, Vec3 top, double footWidth, double topWidth,
                                          ColorWrapper color, float opacity, int maxAge) {
        var beam = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(foot.add(0, 0.08, 0)))
                .setup(new Vector3(top), footWidth, topWidth);
        beam.setAlpha(opacity)
                .color(FXColorFunction.constant(color))
                .alpha((fx, alpha, partial) -> {
                    float t = Mth.clamp((fx.getAge() + partial) / maxAge, 0F, 1F);
                    float fade = 1F - t;
                    return alpha * fade * fade;
                })
                .setMaxAge(maxAge);
    }

    private static int pickColor(RandomSource random, boolean downpour) {
        float roll = random.nextFloat();
        if (downpour) {
            if (roll < 0.35F) return COLOR_STAR_GOLD;
            if (roll < 0.72F) return COLOR_ICE_BLUE;
            if (roll < 0.90F) return COLOR_MOON_WHITE;
            return COLOR_INDIGO;
        }
        if (roll < 0.55F) return COLOR_ICE_BLUE;
        if (roll < 0.85F) return COLOR_MOON_WHITE;
        return COLOR_INDIGO;
    }

    /**
     * Smooth frame-interpolated terrain-hugging boundary ring: samples fastGroundY at the exact interpolated
     * player/entity position every render frame so there is zero tick-stepping or movement stutter.
     */
    private static void renderGroundRing(VertexConsumer vertices, Vec3 camPos, RainFieldState field, float partial) {
        Vec3 c = field.interpolatedAnchor(effectLevel, partial);
        RingTrig trig = field.downpour ? DOWNPOUR_TRIG : UMBRELLA_TRIG;
        int segments = trig.segments;
        long now = effectLevel.getGameTime();
        double[] heights = field.sampleRingHeights(effectLevel, c, trig, now);

        int rgb = field.downpour ? COLOR_STAR_GOLD : COLOR_ICE_BLUE;
        float pulse = 0.85F + 0.15F * Mth.sin(((now % 24000L) + partial) * 0.15F);
        float alpha = (field.downpour ? 0.44F : 0.32F) * pulse;
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        double inner = field.radius - 0.16;
        double outer = field.radius + 0.10;
        double cx = c.x - camPos.x;
        double cz = c.z - camPos.z;

        for (int i = 0; i < segments; i++) {
            double h = heights[i];
            if (Double.isNaN(h)) continue;
            double prevH = heights[(i - 1 + segments) % segments];
            double nextH = heights[(i + 1) % segments];
            double yLeft = (!Double.isNaN(prevH) && Math.abs(prevH - h) <= 0.55) ? (prevH + h) * 0.5 : h;
            double yRight = (!Double.isNaN(nextH) && Math.abs(nextH - h) <= 0.55) ? (nextH + h) * 0.5 : h;
            double c0 = trig.edgeCos[i], s0 = trig.edgeSin[i];
            double c1 = trig.edgeCos[(i + 1) % segments], s1 = trig.edgeSin[(i + 1) % segments];
            float y0 = (float) (yLeft + 0.04 - camPos.y);
            float y1 = (float) (yRight + 0.04 - camPos.y);
            vertices.addVertex((float) (cx + c0 * inner), y0, (float) (cz + s0 * inner)).setColor(r, g, b, 0F);
            vertices.addVertex((float) (cx + c1 * inner), y1, (float) (cz + s1 * inner)).setColor(r, g, b, 0F);
            vertices.addVertex((float) (cx + c1 * outer), y1, (float) (cz + s1 * outer)).setColor(r, g, b, alpha);
            vertices.addVertex((float) (cx + c0 * outer), y0, (float) (cz + s0 * outer)).setColor(r, g, b, alpha);
        }
    }

    /** 3D volumetric sweeping crest wave + rising starlight curtain covering the full 10-block meteor blast radius. */
    private static void renderImpactWave(VertexConsumer vertices, Vec3 camPos, ImpactWave wave, float partial) {
        float age = wave.age + partial;
        float progress = Mth.clamp(age / wave.expansionTicks, 0F, 1F);
        float fade = 1F - Mth.clamp((age - 3F) / (wave.maxAge - 3F), 0F, 1F);
        fade *= fade;
        if (fade <= 0.005F) return;

        double radius = Mth.lerp(progress * (2F - progress), 0.85, wave.maxRadius);
        double wake = Math.max(0.0, radius - 2.65);
        double shoulder = Math.max(0.0, radius - 0.65);
        double leading = radius + 0.85;
        double curtainTopR = Math.max(0.0, radius - 0.38);

        Vec3 origin = wave.center;
        double topProbe = origin.y + 6.0;
        double cx = origin.x - camPos.x;
        double cz = origin.z - camPos.z;

        // Sample terrain Y at the expanding wave crest so the shockwave rides cleanly over hills and valleys.
        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            double gx = origin.x + WAVE_COS[i] * radius;
            double gz = origin.z + WAVE_SIN[i] * radius;
            double gy = fastGroundY(effectLevel, gx, topProbe, gz, SCRATCH_POS);
            WAVE_GROUND_SCRATCH[i] = Double.isNaN(gy) ? origin.y : gy;
        }

        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            int next = (i + 1) % WAVE_SEGMENTS;
            double yA = WAVE_GROUND_SCRATCH[i] - camPos.y;
            double yB = WAVE_GROUND_SCRATCH[next] - camPos.y;
            if (Math.abs(yA - yB) > 2.5) {
                yB = yA;
            }
            double c0 = WAVE_COS[i], s0 = WAVE_SIN[i];
            double c1 = WAVE_COS[next], s1 = WAVE_SIN[next];

            // 1. Ice-blue trailing wake
            waveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    wake, yA + 0.14, yB + 0.14, 0.55F, 0.91F, 1.0F, 0F,
                    shoulder, yA + 0.18, yB + 0.18, 0.65F, 0.92F, 1.0F, 0.38F * fade);
            // 2. Golden-white rising shoulder -> crest
            waveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    shoulder, yA + 0.18, yB + 0.18, 0.85F, 0.93F, 1.0F, 0.38F * fade,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.95F, 0.72F, 0.98F * fade);
            // 3. Leading white-gold outer bloom
            waveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.96F, 0.78F, 0.98F * fade,
                    leading, yA + 0.18, yB + 0.18, 1.0F, 0.90F, 0.56F, 0F);
            // 4. Tall rising luminous starlight curtain wall (gives unmistakable 3D volume to the 10-block blast)
            waveStrip(vertices, cx, cz, c0, s0, c1, s1,
                    radius, yA + 0.52, yB + 0.52, 1.0F, 0.96F, 0.82F, 0.82F * fade,
                    curtainTopR, yA + 1.95, yB + 1.95, 0.70F, 0.92F, 1.0F, 0F);
        }
    }

    private static void waveStrip(VertexConsumer vertices, double cx, double cz,
                                  double c0, double s0, double c1, double s1,
                                  double rIn, double yIn0, double yIn1, float crIn, float cgIn, float cbIn, float aIn,
                                  double rOut, double yOut0, double yOut1, float crOut, float cgOut, float cbOut, float aOut) {
        vertices.addVertex((float) (cx + c0 * rIn), (float) yIn0, (float) (cz + s0 * rIn)).setColor(crIn, cgIn, cbIn, aIn);
        vertices.addVertex((float) (cx + c1 * rIn), (float) yIn1, (float) (cz + s1 * rIn)).setColor(crIn, cgIn, cbIn, aIn);
        vertices.addVertex((float) (cx + c1 * rOut), (float) yOut1, (float) (cz + s1 * rOut)).setColor(crOut, cgOut, cbOut, aOut);
        vertices.addVertex((float) (cx + c0 * rOut), (float) yOut0, (float) (cz + s0 * rOut)).setColor(crOut, cgOut, cbOut, aOut);
    }

    private static void renderRipple(VertexConsumer vertices, Vec3 camPos, GroundRipple ripple, float partial) {
        float p = Mth.clamp((ripple.age + partial) / ripple.maxAge, 0F, 1F);
        float ease = 1F - (1F - p) * (1F - p);
        float fade = (1F - p) * (1F - p);
        double radius = Mth.lerp(ease, ripple.startRadius, ripple.endRadius);
        double thickness = Mth.lerp(p, 0.055, 0.022);
        Vec3 c = ripple.pos.subtract(camPos);
        float r = ((ripple.color >> 16) & 0xFF) / 255F;
        float g = ((ripple.color >> 8) & 0xFF) / 255F;
        float b = (ripple.color & 0xFF) / 255F;
        double in = Math.max(0.01, radius - thickness);
        double out = radius + thickness;
        float alpha = 0.65F * fade;
        float cy = (float) c.y;
        for (int i = 0; i < RIPPLE_SEGMENTS; i++) {
            int next = (i + 1) % RIPPLE_SEGMENTS;
            double c0 = RIPPLE_COS[i], s0 = RIPPLE_SIN[i];
            double c1 = RIPPLE_COS[next], s1 = RIPPLE_SIN[next];
            vertices.addVertex((float) (c.x + c0 * in), cy, (float) (c.z + s0 * in)).setColor(r, g, b, alpha * 0.2F);
            vertices.addVertex((float) (c.x + c1 * in), cy, (float) (c.z + s1 * in)).setColor(r, g, b, alpha * 0.2F);
            vertices.addVertex((float) (c.x + c1 * out), cy, (float) (c.z + s1 * out)).setColor(r, g, b, alpha);
            vertices.addVertex((float) (c.x + c0 * out), cy, (float) (c.z + s0 * out)).setColor(r, g, b, alpha);
        }
    }

    private static void renderStarTail(VertexConsumer vertices, Vec3 camPos, Vec3 cameraRight, FallingStar star, float partial) {
        Vec3 head = star.prevPos.lerp(star.pos, partial).subtract(camPos);
        StarRainTrail.draw(vertices, head, cameraRight, star.velocity.normalize(), star.radius, star.tailLength,
                star.color, Mth.clamp((star.age + partial) / 2F, 0F, 1F));
    }

    private static void syncRainLoopSound(Player player) {
        RAIN_LOOP_SOUNDS.removeIf(ClientSoundsAA.TrackingSound::isStopped);
        if (!SoundsAA.isClientEnabled() || player == null || (UMBRELLA_FIELDS.isEmpty() && DOWNPOUR_FIELDS.isEmpty())) {
            if (!RAIN_LOOP_SOUNDS.isEmpty()) {
                for (var s : RAIN_LOOP_SOUNDS) s.fadeOut();
                RAIN_LOOP_SOUNDS.clear();
            }
            nextRainLayerTick = Long.MIN_VALUE;
            return;
        }
        Vec3 listener = player.position();
        Vec3 nearest = null;
        double nearestDistSqr = Double.MAX_VALUE;
        for (var field : UMBRELLA_FIELDS.values()) {
            double d = field.anchor.distanceToSqr(listener);
            if (d < nearestDistSqr) {
                nearestDistSqr = d;
                nearest = field.anchor;
            }
        }
        for (var field : DOWNPOUR_FIELDS.values()) {
            double d = field.anchor.distanceToSqr(listener);
            if (d < nearestDistSqr) {
                nearestDistSqr = d;
                nearest = field.anchor;
            }
        }
        if (nearest == null) return;
        // Keep the ambient rain centered on the player while standing inside a field so stereo/distance stays natural.
        rainLoopAnchor = nearestDistSqr <= RainySeasonCombat.RAIN_RADIUS * RainySeasonCombat.RAIN_RADIUS
                ? listener.add(0, 1.2, 0) : nearest.add(0, 1.2, 0);
        SoundBindingsAA.SoundBinding binding = SoundBindingsAA.binding(SoundsAA.RAINY_SEASON_RAIN_LOOP.getId());
        if (binding.isDisabled()) return;

        long now = effectLevel.getGameTime();
        if (binding.mode() instanceof SoundBindingsAA.PlaybackMode.CrossfadeLoop cf) {
            if (RAIN_LOOP_SOUNDS.isEmpty() || now >= nextRainLayerTick) {
                nextRainLayerTick = now + cf.intervalTicks();
                long fadeStartTick = now + cf.holdTicks();
                var layer = ClientSoundsAA.startTracking(
                        SoundsAA.RAINY_SEASON_RAIN_LOOP.get(),
                        () -> rainLoopAnchor,
                        false, 0.40F, 1.0F, cf.fadeInTicks(), cf.fadeOutTicks(),
                        () -> effectLevel != null && effectLevel.getGameTime() < fadeStartTick
                                && (!UMBRELLA_FIELDS.isEmpty() || !DOWNPOUR_FIELDS.isEmpty()));
                if (layer != null) {
                    RAIN_LOOP_SOUNDS.add(layer);
                }
            }
        } else if (RAIN_LOOP_SOUNDS.isEmpty()) {
            var loop = ClientSoundsAA.startTracking(
                    SoundsAA.RAINY_SEASON_RAIN_LOOP.get(),
                    () -> rainLoopAnchor,
                    true, 0.55F, 1.0F, 8, 10,
                    () -> !UMBRELLA_FIELDS.isEmpty() || !DOWNPOUR_FIELDS.isEmpty());
            if (loop != null) {
                RAIN_LOOP_SOUNDS.add(loop);
            }
        }
    }

    private static void useLevel(ClientLevel current) {
        if (effectLevel != current) {
            effectLevel = current;
            UMBRELLA_FIELDS.clear();
            DOWNPOUR_FIELDS.clear();
            ENTITY_NEXT_STAR.clear();
            STARS_FALLING.clear();
            RIPPLES.clear();
            IMPACT_WAVES.clear();
            IMPACT_FLASHES.clear();
            SPARKS.clear();
            for (var s : RAIN_LOOP_SOUNDS) {
                s.stopImmediately();
            }
            RAIN_LOOP_SOUNDS.clear();
            nextRainLayerTick = Long.MIN_VALUE;
            for (var sound : STAR_FALL_SOUNDS.values()) {
                sound.stopImmediately();
            }
            STAR_FALL_SOUNDS.clear();
        }
    }

    private static final class RingTrig {
        private final int segments;
        private final double[] centerCos;
        private final double[] centerSin;
        private final double[] edgeCos;
        private final double[] edgeSin;

        private RingTrig(int segments) {
            this.segments = segments;
            this.centerCos = new double[segments];
            this.centerSin = new double[segments];
            this.edgeCos = new double[segments];
            this.edgeSin = new double[segments];
            double halfStep = Math.PI / segments;
            for (int i = 0; i < segments; i++) {
                double a = i * Math.TAU / segments;
                centerCos[i] = Math.cos(a);
                centerSin[i] = Math.sin(a);
                double edge = a - halfStep;
                edgeCos[i] = Math.cos(edge);
                edgeSin[i] = Math.sin(edge);
            }
        }
    }

    private static final class RainFieldState {
        private final boolean downpour;
        private final double radius;
        private final double maxY;
        private int trackedEntityId = RainySeasonEffect.STATIONARY;
        private Vec3 anchor;
        private long lastSyncTick;
        private double[] cachedRingY;
        private double cachedRingX = Double.NaN;
        private double cachedRingYPos = Double.NaN;
        private double cachedRingZ = Double.NaN;
        private long cachedRingTick = Long.MIN_VALUE;

        private RainFieldState(boolean downpour, double radius, double maxY, Vec3 anchor, long lastSyncTick) {
            this.downpour = downpour;
            this.radius = radius;
            this.maxY = maxY;
            this.anchor = anchor;
            this.lastSyncTick = lastSyncTick;
        }

        private void updateAnchor(ClientLevel level) {
            if (trackedEntityId >= 0) {
                Entity entity = level.getEntity(trackedEntityId);
                if (entity instanceof LivingEntity living && living.isAlive()) {
                    anchor = living.position();
                } else {
                    trackedEntityId = RainySeasonEffect.STATIONARY;
                }
            }
        }

        private Vec3 interpolatedAnchor(ClientLevel level, float partial) {
            if (trackedEntityId >= 0 && level.getEntity(trackedEntityId) instanceof LivingEntity living && living.isAlive()) {
                return living.getPosition(partial);
            }
            return anchor;
        }

        private double[] sampleRingHeights(ClientLevel level, Vec3 c, RingTrig trig, long now) {
            boolean moved = cachedRingY == null
                    || Math.abs(c.x - cachedRingX) > 0.08
                    || Math.abs(c.z - cachedRingZ) > 0.08
                    || Math.abs(c.y - cachedRingYPos) > 0.08
                    || now - cachedRingTick >= 4;
            if (!moved) {
                return cachedRingY;
            }
            if (cachedRingY == null || cachedRingY.length != trig.segments) {
                cachedRingY = new double[trig.segments];
            }
            double topY = effectiveTopY(level, c);
            for (int i = 0; i < trig.segments; i++) {
                cachedRingY[i] = fastGroundY(level, c.x + trig.centerCos[i] * radius, topY,
                        c.z + trig.centerSin[i] * radius, SCRATCH_POS);
            }
            cachedRingX = c.x;
            cachedRingYPos = c.y;
            cachedRingZ = c.z;
            cachedRingTick = now;
            return cachedRingY;
        }

        private double effectiveTopY(ClientLevel level, Vec3 center) {
            Vec3 base = center.add(0, 1.4, 0);
            Vec3 top = center.add(0, maxY, 0);
            var ceiling = level.clip(new ClipContext(base, top, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            return ceiling.getType() == HitResult.Type.BLOCK ? Math.max(base.y, ceiling.getLocation().y - 0.1) : top.y;
        }
    }

    private static final class ImpactWave {
        private final Vec3 center;
        private final double maxRadius;
        private final float expansionTicks;
        private final int maxAge;
        private int age;

        private ImpactWave(Vec3 center, double maxRadius, float expansionTicks, int maxAge) {
            this.center = center;
            this.maxRadius = maxRadius;
            this.expansionTicks = expansionTicks;
            this.maxAge = maxAge;
        }
    }

    private static final class ImpactFlash {
        private final Vec3 pos;
        private final double startRadius;
        private final double maxRadius;
        private final int maxAge;
        private final int tint;
        private final int accent;
        private final double minAngularRadius;
        private final double viewBias;
        private int age;

        private ImpactFlash(Vec3 pos, double startRadius, double maxRadius, int maxAge,
                            int tint, int accent, double minAngularRadius, double viewBias) {
            this.pos = pos;
            this.startRadius = startRadius;
            this.maxRadius = maxRadius;
            this.maxAge = maxAge;
            this.tint = tint;
            this.accent = accent;
            this.minAngularRadius = minAngularRadius;
            this.viewBias = viewBias;
        }
    }

    private static final class FallingStar {
        private Vec3 prevPos;
        private Vec3 pos;
        private final Vec3 velocity;
        private final double stopY;
        private final int maxAge;
        private final int color;
        private final float radius;
        private final float tailLength;
        private int age;

        private FallingStar(Vec3 pos, Vec3 velocity, double stopY, int maxAge, int color, float radius,
                            float tailLength) {
            this.prevPos = pos;
            this.pos = pos;
            this.velocity = velocity;
            this.stopY = stopY;
            this.maxAge = maxAge;
            this.color = color;
            this.radius = radius;
            this.tailLength = tailLength;
        }
    }

    private static final class GroundRipple {
        private final Vec3 pos;
        private final float startRadius;
        private final float endRadius;
        private final int maxAge;
        private final int color;
        private int age;

        private GroundRipple(Vec3 pos, float startRadius, float endRadius, int maxAge, int color) {
            this.pos = pos;
            this.startRadius = startRadius;
            this.endRadius = endRadius;
            this.maxAge = maxAge;
            this.color = color;
        }
    }

    private static final class Spark {
        private Vec3 prevPos;
        private Vec3 pos;
        private Vec3 velocity;
        private final float gravity;
        private final int maxAge;
        private final int color;
        private final float radius;
        private final boolean flash;
        private int age;

        private Spark(Vec3 pos, Vec3 velocity, float gravity, int maxAge, int color, float radius) {
            this(pos, velocity, gravity, maxAge, color, radius, false);
        }

        private Spark(Vec3 pos, Vec3 velocity, float gravity, int maxAge, int color, float radius, boolean flash) {
            this.prevPos = pos;
            this.pos = pos;
            this.velocity = velocity;
            this.gravity = gravity;
            this.maxAge = maxAge;
            this.color = color;
            this.radius = radius;
            this.flash = flash;
        }
    }
}
