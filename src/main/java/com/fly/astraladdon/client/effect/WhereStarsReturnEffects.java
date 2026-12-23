package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.common.event.handler.WhereStarsReturnHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class WhereStarsReturnEffects {
    private static final int MAX_ACTIVE_STARS = 96;
    private static final int MAX_RIPPLES = 12;
    private static final int TRAIL_SAMPLES = 14;
    private static final int FADE_TICKS = 6;
    private static final int DART_TICKS = 5;
    private static final int ASCEND_TICKS = 28;
    private static final int RIPPLE_TICKS = 16;
    private static final int RIPPLE_SEGMENTS = 20;
    private static final float HOMING_TRAIL_SPAN = 0.24F;
    private static final float MAIN_HOMING_TRAIL_SPAN = 0.30F;
    private static final float ORBIT_TRAIL_TICKS = 6.5F;
    private static final float ASCEND_TRAIL_TICKS = 5.5F;

    private static final RenderType LIGHT = type("where_stars_return_light", VertexFormat.Mode.TRIANGLES);
    private static final RenderType RIBBONS = type("where_stars_return_ribbons", VertexFormat.Mode.QUADS);

    private static final List<ReturningStar> STARS = new ArrayList<>();
    private static final List<AbsorptionRipple> RIPPLES = new ArrayList<>();
    private static ClientLevel level;

    private WhereStarsReturnEffects() {}

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LIGHT);
        event.registerRenderBuffer(RIBBONS);
    }

    private static RenderType type(String name, VertexFormat.Mode mode) {
        return RenderType.create(AstralAddon.key(name).toString(), DefaultVertexFormat.POSITION_COLOR,
                mode, 8192, false, false, RenderTypeBuilder.builder().shader(RenderStateShard.POSITION_COLOR_SHADER)
                        .disableTexture().disableDepthMask().disableCull()
                        .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());
    }

    public static void clear() {
        useLevel(null);
    }

    private static void useLevel(ClientLevel current) {
        if (level != current) {
            STARS.clear();
            RIPPLES.clear();
            level = current;
        }
    }

    public record StarSeed(Vec3 position, double radius, boolean mainStar) {}

    public static void spawnFromConstellation(int absorberId, int glowColor, int flightTicks,
                                              Vec3 constellationCenter, List<StarSeed> seeds) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (level == null || seeds.isEmpty()) return;
        long now = level.getGameTime();
        RandomSource random = level.random;
        int companionIdx = 0;

        for (StarSeed seed : seeds) {
            if (STARS.size() >= MAX_ACTIVE_STARS) STARS.removeFirst();
            Vec3 outward = seed.position().subtract(constellationCenter);
            if (outward.lengthSqr() < 1.0E-4) {
                double angle = random.nextDouble() * Math.TAU;
                outward = new Vec3(Math.cos(angle), 0.35, Math.sin(angle));
            } else {
                outward = outward.normalize();
            }
            int delay = seed.mainStar()
                    ? WhereStarsReturnHandler.MAIN_STAR_DELAY
                    : companionIdx++ * WhereStarsReturnHandler.COMPANION_STAGGER;
            double lift = seed.mainStar() ? 1.15 + random.nextDouble() * 0.45 : 0.45 + random.nextDouble() * 0.55;
            double spread = seed.mainStar() ? 1.1 : 0.75 + random.nextDouble() * 0.55;
            Vec3 launchOffset = outward.scale(spread).add(0, lift, 0);
            double sideSign = (companionIdx & 1) == 0 ? 1.0 : -1.0;
            STARS.add(new ReturningStar(
                    absorberId, seed.mainStar(), glowColor,
                    Mth.clamp(seed.radius(), 0.036, 0.14),
                    seed.position(), launchOffset, sideSign,
                    now + delay, Math.max(10, flightTicks), random.nextFloat() * Mth.TWO_PI));
        }
    }

    /** Called when local player mana is restored by Where Stars Return so orbiting stars visibly rush in. */
    public static void onLocalManaRestored(boolean starPool) {
        var client = Minecraft.getInstance();
        if (client.player == null || level == null) return;
        int localId = client.player.getId();
        long now = level.getGameTime();
        for (ReturningStar star : STARS) {
            if (star.absorberId == localId && star.phase == Phase.ORBITING && star.mainStar == starPool) {
                star.beginDart(client.player, now);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (level == null || client.isPaused()) return;
        long now = level.getGameTime();

        RIPPLES.removeIf(ripple -> now - ripple.started >= RIPPLE_TICKS);
        if (STARS.isEmpty()) return;

        for (int i = STARS.size() - 1; i >= 0; i--) {
            ReturningStar star = STARS.get(i);
            if (!star.tick(level, now, client.player)) {
                STARS.remove(i);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var client = Minecraft.getInstance();
        useLevel(client.level);
        if (level == null || (STARS.isEmpty() && RIPPLES.isEmpty())) return;

        var camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        Vec3 right = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
        Vec3 up = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
        var look = camera.getLookVector();
        Vec3 forward = new Vec3(look.x(), look.y(), look.z());
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = level.getGameTime();
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson()
                && camera.getEntity() == client.player;

        var buffers = client.renderBuffers().bufferSource();
        var lights = buffers.getBuffer(LIGHT);
        var ribbons = buffers.getBuffer(RIBBONS);

        for (ReturningStar star : STARS) {
            star.render(level, lights, ribbons, cameraPos, right, up, forward, now, partial,
                    localFirstPerson && client.player != null && star.absorberId == client.player.getId());
        }
        for (AbsorptionRipple ripple : RIPPLES) {
            ripple.render(level, ribbons, cameraPos, now, partial);
        }

        buffers.endBatch(LIGHT);
        buffers.endBatch(RIBBONS);
    }

    private static int countOrbiting(int absorberId) {
        int count = 0;
        for (ReturningStar star : STARS) {
            if (star.absorberId == absorberId && star.phase == Phase.ORBITING) count++;
        }
        return count;
    }

    private static void evictOldestOrbiting(int absorberId, Player absorber, long now) {
        for (ReturningStar star : STARS) {
            if (star.absorberId == absorberId && star.phase == Phase.ORBITING) {
                star.beginAscend(absorber, now);
                return;
            }
        }
    }

    private static boolean poolIsFull(Player player, boolean mainStar) {
        var mana = player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        if (mana == null) return false;
        return mainStar
                ? mana.stars() + 1.0E-4 >= mana.starCapacity()
                : mana.mana() + 1.0E-4 >= mana.capacity();
    }

    private static void spawnAbsorbMotes(Vec3 pos, int glowColor, boolean mainStar, RandomSource random) {
        int count = mainStar ? 8 : 3;
        ColorWrapper tint = ColorWrapper.opaque(glowColor);
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double speed = mainStar ? 0.045 + random.nextDouble() * 0.045 : 0.028 + random.nextDouble() * 0.026;
            Vec3 vel = new Vec3(Math.cos(angle) * speed, 0.015 + random.nextDouble() * 0.032, Math.sin(angle) * speed);
            particles.spawn(new Vector3(pos))
                    .setScale((mainStar ? 0.075F : 0.048F) + random.nextFloat() * 0.03F)
                    .setAlpha(mainStar ? 0.78F : 0.56F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(i == 0 ? ColorWrapper.WHITE : tint))
                    .setMotion(new Vector3(vel))
                    .setMaxAge(7 + random.nextInt(5));
        }
    }

    private enum Phase {
        WAITING,
        HOMING,
        ORBITING,
        DARTING,
        ASCENDING,
        FADING
    }

    private static final class ReturningStar {
        private final int absorberId;
        private final boolean mainStar;
        private final int glowColor;
        private final double baseRadius;
        private final Vec3 startPos;
        private final Vec3 launchOffset;
        private final double sideSign;
        private final long launchTick;
        private final int flightTicks;
        private final float orbitAngleSeed;
        private final float orbitSpeed;
        private final double orbitRadius;
        private final double orbitHeight;
        private final float orbitTilt;

        private Phase phase = Phase.WAITING;
        private long phaseStartTick;
        private long orbitExpiresAt;
        private Vec3 phaseOrigin;
        private Vec3 ascendHorizVel = Vec3.ZERO;
        private boolean fadedFromDart;
        private Vec3 lastWorldTarget;

        private ReturningStar(int absorberId, boolean mainStar, int glowColor, double baseRadius,
                              Vec3 startPos, Vec3 launchOffset, double sideSign,
                              long launchTick, int flightTicks, float orbitAngleSeed) {
            this.absorberId = absorberId;
            this.mainStar = mainStar;
            this.glowColor = glowColor;
            this.baseRadius = baseRadius;
            this.startPos = startPos;
            this.launchOffset = launchOffset;
            this.sideSign = sideSign;
            this.launchTick = launchTick;
            this.flightTicks = flightTicks;
            this.orbitAngleSeed = orbitAngleSeed;
            this.orbitSpeed = (mainStar ? 0.085F : 0.105F) * (sideSign > 0 ? 1F : -1F);
            this.orbitRadius = mainStar ? 0.88 : 0.70 + (orbitAngleSeed % 0.24);
            this.orbitHeight = mainStar ? 1.42 : 1.15 + (orbitAngleSeed % 0.28);
            this.orbitTilt = (float) ((sideSign > 0 ? 0.24 : -0.24) + (mainStar ? 0.08 : 0.0));
            this.phaseOrigin = startPos;
            this.lastWorldTarget = startPos;
        }

        private boolean tick(ClientLevel level, long now, Player localPlayer) {
            Player absorber = level.getEntity(absorberId) instanceof Player p && p.isAlive() ? p : null;
            if (absorber != null) lastWorldTarget = absorberChest(absorber, 1F);

            switch (phase) {
                case WAITING -> {
                    if (now >= launchTick) {
                        phase = Phase.HOMING;
                        phaseStartTick = now;
                    }
                    return true;
                }
                case HOMING -> {
                    if (absorber == null) {
                        beginAscend(null, now);
                        return true;
                    }
                    if (now - phaseStartTick >= flightTicks) {
                        if (WhereStarsReturnHandler.hasCharm(absorber) && poolIsFull(absorber, mainStar)) {
                            if (countOrbiting(absorberId) >= WhereStarsReturnHandler.MAX_ORBITING) {
                                evictOldestOrbiting(absorberId, absorber, now);
                            }
                            phaseOrigin = sampleHomingCurve(lastWorldTarget, 1F);
                            phase = Phase.ORBITING;
                            phaseStartTick = now;
                            orbitExpiresAt = now + WhereStarsReturnHandler.ORBIT_HOLD_TICKS;
                        } else {
                            completeAbsorption(absorber, now, level.random, absorber == localPlayer, false);
                        }
                    }
                    return true;
                }
                case ORBITING -> {
                    if (absorber == null || !WhereStarsReturnHandler.hasCharm(absorber) || now >= orbitExpiresAt) {
                        beginAscend(absorber, now);
                        return true;
                    }
                    if (!poolIsFull(absorber, mainStar)) {
                        beginDart(absorber, now);
                        return true;
                    }
                    return true;
                }
                case DARTING -> {
                    if (absorber == null) {
                        phase = Phase.FADING;
                        phaseStartTick = now;
                        fadedFromDart = true;
                        return true;
                    }
                    if (now - phaseStartTick >= DART_TICKS) {
                        completeAbsorption(absorber, now, level.random, absorber == localPlayer, true);
                    }
                    return true;
                }
                case ASCENDING -> {
                    return now - phaseStartTick < ASCEND_TICKS;
                }
                case FADING -> {
                    return now - phaseStartTick < FADE_TICKS;
                }
            }
            return false;
        }

        private void beginDart(Player absorber, long now) {
            float orbitAge = now - phaseStartTick;
            phaseOrigin = sampleOrbitBlended(absorber, orbitAge, 1F);
            phase = Phase.DARTING;
            phaseStartTick = now;
        }

        private void beginAscend(Player absorber, long now) {
            if (phase == Phase.ORBITING && absorber != null) {
                float orbitAge = now - phaseStartTick;
                phaseOrigin = sampleOrbitBlended(absorber, orbitAge, 1F);
                Vec3 prev = sampleOrbitBlended(absorber, Math.max(0F, orbitAge - 0.5F), 1F);
                Vec3 tangent = phaseOrigin.subtract(prev).scale(2.0);
                ascendHorizVel = new Vec3(tangent.x, 0, tangent.z);
                if (ascendHorizVel.lengthSqr() > 0.025) ascendHorizVel = ascendHorizVel.normalize().scale(0.15);
            } else if (phase == Phase.HOMING) {
                float u = Mth.clamp((now - phaseStartTick) / (float) flightTicks, 0F, 1F);
                phaseOrigin = sampleHomingCurve(lastWorldTarget, u);
                Vec3 prev = sampleHomingCurve(lastWorldTarget, Math.max(0F, u - 0.05F));
                Vec3 tangent = phaseOrigin.subtract(prev);
                ascendHorizVel = tangent.lengthSqr() > 1E-5
                        ? new Vec3(tangent.x, 0, tangent.z).normalize().scale(0.12)
                        : Vec3.ZERO;
            } else {
                ascendHorizVel = Vec3.ZERO;
            }
            phase = Phase.ASCENDING;
            phaseStartTick = now;
        }

        private void completeAbsorption(Player absorber, long now, RandomSource random, boolean local, boolean fromDart) {
            phase = Phase.FADING;
            phaseStartTick = now;
            fadedFromDart = fromDart;
            Vec3 motePos = local
                    ? absorber.position().add(0, absorber.getBbHeight() * 0.55, 0)
                    : absorberChest(absorber, 1F);
            spawnAbsorbMotes(motePos, glowColor, mainStar, random);
            if (mainStar) {
                if (RIPPLES.size() >= MAX_RIPPLES) RIPPLES.removeFirst();
                RIPPLES.add(new AbsorptionRipple(absorberId, glowColor, now));
            }
        }

        private Vec3 sampleHomingCurve(Vec3 target, float t) {
            float u = t * t * (3F - 2F * t);
            float inv = 1F - u;
            Vec3 toTarget = target.subtract(startPos);
            double dist = toTarget.length();
            Vec3 side = dist > 1E-4
                    ? new Vec3(-toTarget.z, 0, toTarget.x).normalize().scale(sideSign * Math.min(1.8, dist * 0.16))
                    : Vec3.ZERO;
            Vec3 ctrl1 = startPos.add(launchOffset).add(side.scale(0.55));
            Vec3 ctrl2 = target.add(side).add(0, mainStar ? 0.65 : 0.30, 0);
            return startPos.scale(inv * inv * inv)
                    .add(ctrl1.scale(3F * inv * inv * u))
                    .add(ctrl2.scale(3F * inv * u * u))
                    .add(target.scale(u * u * u));
        }

        private Vec3 sampleOrbitPos(Vec3 playerBase, float age) {
            float angle = orbitAngleSeed + age * orbitSpeed;
            double x = Math.cos(angle) * orbitRadius;
            double z = Math.sin(angle) * orbitRadius;
            double y = orbitHeight + Math.sin(angle + orbitTilt) * 0.22 + Math.sin(age * 0.14F) * 0.05;
            return playerBase.add(x, y, z);
        }

        private Vec3 sampleOrbitBlended(Player player, float age, float partial) {
            Vec3 orbitPos = sampleOrbitPos(player.getPosition(partial), age);
            float blend = Mth.clamp(age / 6F, 0F, 1F);
            return blend >= 1F ? orbitPos : phaseOrigin.lerp(orbitPos, blend * blend * (3F - 2F * blend));
        }

        private Vec3 sampleAscendPos(float age) {
            double horizFactor = (1.0 - Math.exp(-0.14 * age)) / 0.14;
            double yRise = 0.045 * age + 0.0042 * age * age;
            return phaseOrigin.add(ascendHorizVel.scale(horizFactor)).add(0, yRise, 0);
        }

        private static Vec3 absorberChest(Player player, float partial) {
            return player.getPosition(partial).add(0, player.getBbHeight() * 0.62, 0);
        }

        private static Vec3 firstPersonTarget(Vec3 cameraPos, Vec3 right, Vec3 up, Vec3 forward) {
            return cameraPos.add(forward.scale(0.55)).subtract(right.scale(0.46)).subtract(up.scale(0.38));
        }

        private void render(ClientLevel level, VertexConsumer lights, VertexConsumer ribbons,
                            Vec3 cameraPos, Vec3 right, Vec3 up, Vec3 forward,
                            long now, float partial, boolean localFirstPerson) {
            Player absorber = level.getEntity(absorberId) instanceof Player p && p.isAlive() ? p : null;
            float span = mainStar ? MAIN_HOMING_TRAIL_SPAN : HOMING_TRAIL_SPAN;

            switch (phase) {
                case WAITING -> {
                    float bob = Mth.sin((now - launchTick + partial) * 0.25F) * 0.02F;
                    Vec3 rel = startPos.add(0, bob, 0).subtract(cameraPos);
                    double drawRadius = baseRadius * (mainStar ? 1.28 : 0.92);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, glowColor, 1F,
                            mainStar ? 0.72F : 0.40F);
                }
                case HOMING -> {
                    Vec3 target = absorber != null
                            ? (localFirstPerson ? firstPersonTarget(cameraPos, right, up, forward) : absorberChest(absorber, partial))
                            : lastWorldTarget;
                    float u = Mth.clamp((now - phaseStartTick + partial) / (float) flightTicks, 0F, 1F);
                    Vec3 head = sampleHomingCurve(target, u);
                    float alpha = localFirstPerson && u > 0.76F
                            ? Mth.clamp(1F - (u - 0.76F) / 0.24F, 0F, 1F)
                            : 1F;
                    Vec3 rel = head.subtract(cameraPos);
                    alpha *= nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailU = Math.max(0F, u - span);
                    if (u - tailU > 0.005F) {
                        var points = new ArrayList<Vec3>(TRAIL_SAMPLES + 1);
                        for (int i = 0; i <= TRAIL_SAMPLES; i++) {
                            float sampleU = Mth.lerp(i / (float) TRAIL_SAMPLES, u, tailU);
                            points.add(sampleHomingCurve(target, sampleU).subtract(cameraPos));
                        }
                        drawAnalyticalRibbon(ribbons, points, right, alpha, localFirstPerson);
                    }
                    double drawRadius = baseRadius * (mainStar ? 1.28 : 0.92);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, glowColor, alpha,
                            mainStar ? 0.58F : 0.24F);
                }
                case ORBITING -> {
                    if (absorber == null) return;
                    float age = (now - phaseStartTick) + partial;
                    Vec3 playerBase = absorber.getPosition(partial);
                    Vec3 head = sampleOrbitBlended(absorber, age, partial);
                    Vec3 rel = head.subtract(cameraPos);
                    float alpha = nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailAge = Math.max(0F, age - ORBIT_TRAIL_TICKS);
                    if (age - tailAge > 0.15F) {
                        var points = new ArrayList<Vec3>(TRAIL_SAMPLES + 1);
                        for (int i = 0; i <= TRAIL_SAMPLES; i++) {
                            float sampleAge = Mth.lerp(i / (float) TRAIL_SAMPLES, age, tailAge);
                            Vec3 p = sampleAge < 6F
                                    ? phaseOrigin.lerp(sampleOrbitPos(playerBase, sampleAge),
                                            smoothstep(sampleAge / 6F))
                                    : sampleOrbitPos(playerBase, sampleAge);
                            points.add(p.subtract(cameraPos));
                        }
                        drawAnalyticalRibbon(ribbons, points, right, alpha * 0.85F, localFirstPerson);
                    }
                    float breathe = 0.5F + 0.5F * Mth.sin(age * 0.22F + orbitAngleSeed);
                    float flare = (mainStar ? 0.45F : 0.20F) + 0.20F * breathe;
                    double drawRadius = baseRadius * (mainStar ? 1.28 : 0.92);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, glowColor, alpha, flare);
                }
                case DARTING -> {
                    Vec3 target = absorber != null
                            ? (localFirstPerson ? firstPersonTarget(cameraPos, right, up, forward) : absorberChest(absorber, partial))
                            : lastWorldTarget;
                    float u = Mth.clamp((now - phaseStartTick + partial) / (float) DART_TICKS, 0F, 1F);
                    Vec3 head = phaseOrigin.lerp(target, u * u);
                    float alpha = (1F - u * 0.72F) * nearCameraFade(head.subtract(cameraPos), forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailU = Math.max(0F, u - 0.55F);
                    if (u - tailU > 0.01F) {
                        var points = new ArrayList<Vec3>(8);
                        for (int i = 0; i <= 7; i++) {
                            float sampleU = Mth.lerp(i / 7F, u, tailU);
                            points.add(phaseOrigin.lerp(target, sampleU * sampleU).subtract(cameraPos));
                        }
                        drawAnalyticalRibbon(ribbons, points, right, alpha, localFirstPerson);
                    }
                    double drawRadius = baseRadius * (mainStar ? 1.28 : 0.92);
                    ConstellationRenderer.star(lights, head.subtract(cameraPos), right, up, drawRadius, glowColor, alpha,
                            mainStar ? 0.55F : 0.25F);
                }
                case ASCENDING -> {
                    float age = (now - phaseStartTick) + partial;
                    float progress = Mth.clamp(age / (float) ASCEND_TICKS, 0F, 1F);
                    float alpha = (1F - progress) * (1F - progress);
                    if (alpha <= 0.01F) return;
                    Vec3 head = sampleAscendPos(age);
                    Vec3 rel = head.subtract(cameraPos);
                    alpha *= nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailAge = Math.max(0F, age - ASCEND_TRAIL_TICKS);
                    if (age - tailAge > 0.15F) {
                        var points = new ArrayList<Vec3>(10);
                        for (int i = 0; i <= 9; i++) {
                            float sampleAge = Mth.lerp(i / 9F, age, tailAge);
                            points.add(sampleAscendPos(sampleAge).subtract(cameraPos));
                        }
                        drawAnalyticalRibbon(ribbons, points, right, alpha * 0.78F, localFirstPerson);
                    }
                    double drawRadius = baseRadius * (mainStar ? 1.24 : 0.90) * (1.0 - 0.35 * progress);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, glowColor, alpha,
                            (mainStar ? 0.45F : 0.20F) * (1F - progress));
                }
                case FADING -> {
                    float fadeProgress = Mth.clamp((now - phaseStartTick + partial) / (float) FADE_TICKS, 0F, 1F);
                    float remain = 1F - fadeProgress;
                    if (remain <= 0.02F) return;
                    Vec3 target = absorber != null
                            ? (localFirstPerson ? firstPersonTarget(cameraPos, right, up, forward) : absorberChest(absorber, partial))
                            : lastWorldTarget;
                    float tailSpan = (fadedFromDart ? 0.50F : span) * remain;
                    float tailU = Math.max(0F, 1F - tailSpan);
                    if (1F - tailU <= 0.005F) return;
                    var points = new ArrayList<Vec3>(10);
                    for (int i = 0; i <= 9; i++) {
                        float sampleU = Mth.lerp(i / 9F, 1F, tailU);
                        Vec3 p = fadedFromDart
                                ? phaseOrigin.lerp(target, sampleU * sampleU)
                                : sampleHomingCurve(target, sampleU);
                        points.add(p.subtract(cameraPos));
                    }
                    drawAnalyticalRibbon(ribbons, points, right, remain * remain * (localFirstPerson ? 0.45F : 0.85F),
                            localFirstPerson);
                }
            }
        }

        private float nearCameraFade(Vec3 rel, Vec3 forward, boolean localFirstPerson) {
            if (!localFirstPerson || rel.lengthSqr() >= 1.8) return 1F;
            float clearance = RadiancePrismEffects.sightOpacity(rel, forward, baseRadius * 2.2);
            return Mth.lerp(Mth.clamp((float) (rel.lengthSqr() / 1.8), 0F, 1F),
                    Mth.lerp(clearance, 0.15F, 1F), 1F);
        }

        private void drawAnalyticalRibbon(VertexConsumer ribbons, List<Vec3> points, Vec3 fallbackRight,
                                          float alpha, boolean localFirstPerson) {
            if (points.size() < 2 || alpha <= 0.02F) return;
            double maxWidth = (mainStar ? 0.042 : 0.023) * (localFirstPerson ? 0.76 : 1.0);
            Vec3 prev = points.getFirst();
            Vec3 prevSide = ribbonSide(prev, points.get(1).subtract(prev), fallbackRight);
            float prevLife = 1F;
            int total = points.size() - 1;
            for (int i = 1; i < points.size(); i++) {
                Vec3 curr = points.get(i);
                if (curr.distanceToSqr(prev) < 1.0E-7) continue;
                Vec3 next = points.get(Math.min(i + 1, total));
                Vec3 tangent = next.subtract(prev);
                Vec3 side = ribbonSide(curr, tangent.lengthSqr() > 1.0E-7 ? tangent : curr.subtract(prev), fallbackRight);
                if (side.dot(prevSide) < 0.0) side = side.scale(-1);
                float life = 1F - (float) i / total;
                float a0 = alpha * prevLife * prevLife * (mainStar ? 0.56F : 0.42F);
                float a1 = alpha * life * life * (mainStar ? 0.56F : 0.42F);
                StarRainTrail.strip(ribbons, prev, curr, prevSide.scale(maxWidth * prevLife),
                        side.scale(maxWidth * life), glowColor, a0, a1);
                StarRainTrail.strip(ribbons, prev, curr, prevSide.scale(maxWidth * 0.34 * prevLife),
                        side.scale(maxWidth * 0.34 * life), 0xFFFFFF, a0 * 0.85F, a1 * 0.85F);
                prev = curr;
                prevSide = side;
                prevLife = life;
            }
        }

        private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 fallback) {
            Vec3 side = tangent.cross(point).normalize();
            return side.lengthSqr() == 0 ? fallback : side;
        }

        private static float smoothstep(float x) {
            float t = Mth.clamp(x, 0F, 1F);
            return t * t * (3F - 2F * t);
        }
    }

    private record AbsorptionRipple(int absorberId, int glowColor, long started) {
        private void render(ClientLevel level, VertexConsumer ribbons, Vec3 cameraPos, long now, float partial) {
            if (!(level.getEntity(absorberId) instanceof Player player) || !player.isAlive()) return;
            float p = Mth.clamp((now - started + partial) / (float) RIPPLE_TICKS, 0F, 1F);
            if (p >= 1F) return;
            float ease = 1F - (1F - p) * (1F - p);
            float fade = (1F - p) * (1F - p) * 0.48F;
            double radius = 0.38 + ease * 0.92;
            Vec3 center = player.getPosition(partial).add(0, 0.14 + p * 0.18, 0).subtract(cameraPos);
            Vec3 prevDir = new Vec3(1, 0, 0);
            for (int i = 1; i <= RIPPLE_SEGMENTS; i++) {
                double angle = i * Math.TAU / RIPPLE_SEGMENTS;
                Vec3 nextDir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                StarRainTrail.strip(ribbons,
                        center.add(prevDir.scale(radius)),
                        center.add(nextDir.scale(radius)),
                        prevDir.scale(0.022), nextDir.scale(0.022),
                        glowColor, fade, fade);
                prevDir = nextDir;
            }
        }
    }
}
