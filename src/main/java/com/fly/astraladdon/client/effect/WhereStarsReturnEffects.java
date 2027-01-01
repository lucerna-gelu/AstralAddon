package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.common.event.handler.WhereStarsReturnHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class WhereStarsReturnEffects {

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

    private static final RenderType LIGHT = RenderTypesAA.TRIANGLES_DEPTH;
    private static final RenderType RIBBONS = RenderTypesAA.QUADS_DEPTH;

    private static final List<ReturningStar> STARS = new ArrayList<>();
    private static final List<AbsorptionRipple> RIPPLES = new ArrayList<>();
    private static ClientLevel level;

    public static void clear() {
        useLevel(null);
    }

    public static void spawnFromConstellation(int absorberId, int glowColor, int flightTicks,
                                              Vec3 constellationCenter, List<StarSeed> seeds) {
        Minecraft client = Minecraft.getInstance();
        useLevel(client.level);
        if (level == null || seeds.isEmpty()) return;
        long now = level.getGameTime();
        RandomSource random = level.random;
        int companionIdx = 0;

        for (StarSeed seed : seeds) {
            if (STARS.size() >= MAX_ACTIVE_STARS) {
                STARS.removeFirst();
            }
            Vec3 outward = seed.position().subtract(constellationCenter);
            if (outward.lengthSqr() < 1.0E-4D) {
                double angle = random.nextDouble() * Math.TAU;
                outward = new Vec3(Math.cos(angle), 0.35D, Math.sin(angle));
            } else {
                outward = outward.normalize();
            }
            int delay = seed.mainStar()
                    ? WhereStarsReturnHandler.MAIN_STAR_DELAY
                    : companionIdx++ * WhereStarsReturnHandler.COMPANION_STAGGER;
            double lift = seed.mainStar()
                    ? 1.15D + random.nextDouble() * 0.45D
                    : 0.45D + random.nextDouble() * 0.55D;
            double spread = seed.mainStar() ? 1.1D : 0.75D + random.nextDouble() * 0.55D;
            Vec3 launchOffset = outward.scale(spread).add(0.0D, lift, 0.0D);
            double sideSign = (companionIdx & 1) == 0 ? 1.0D : -1.0D;
            STARS.add(new ReturningStar(
                    absorberId, seed.mainStar(), glowColor,
                    Mth.clamp(seed.radius(), 0.036D, 0.14D),
                    seed.position(), launchOffset, sideSign,
                    now + delay, Math.max(10, flightTicks), random.nextFloat() * Mth.TWO_PI));
        }
    }

    public static void onLocalManaRestored(boolean starPool) {
        Minecraft client = Minecraft.getInstance();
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

    public static void tick(ClientLevel activeLevel, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);

        RIPPLES.removeIf(ripple -> now - ripple.started >= RIPPLE_TICKS);
        if (STARS.isEmpty()) return;

        for (int i = STARS.size() - 1; i >= 0; i--) {
            ReturningStar star = STARS.get(i);
            if (!star.tick(level, now, client.player)) {
                STARS.remove(i);
            }
        }
    }

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel activeLevel, float partial, long now) {
        Minecraft client = Minecraft.getInstance();
        useLevel(activeLevel);
        if (STARS.isEmpty() && RIPPLES.isEmpty()) return;

        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        Vec3 right = new Vector3(1.0D, 0.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        Vec3 up = new Vector3(0.0D, 1.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        Vector3f look = camera.getLookVector();
        Vec3 forward = new Vec3(look.x(), look.y(), look.z());
        boolean localFirstPerson = client.options.getCameraType().isFirstPerson()
                && camera.getEntity() == client.player;

        VertexConsumer lights = buffers.getBuffer(LIGHT);
        VertexConsumer ribbons = buffers.getBuffer(RIBBONS);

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

    private static void useLevel(ClientLevel current) {
        if (level != current) {
            STARS.clear();
            RIPPLES.clear();
            level = current;
        }
    }

    private static int countOrbiting(int absorberId) {
        int count = 0;
        for (ReturningStar star : STARS) {
            if (star.absorberId == absorberId && star.phase == Phase.ORBITING) {
                count++;
            }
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
        StellarMana mana = player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        if (mana == null) return false;
        return mainStar
                ? mana.stars() + 1.0E-4D >= mana.starCapacity()
                : mana.mana() + 1.0E-4D >= mana.capacity();
    }

    private static void spawnAbsorbMotes(Vec3 pos, int glowColor, boolean mainStar, RandomSource random) {
        int count = mainStar ? 8 : 3;
        ColorWrapper tint = ColorWrapper.opaque(glowColor);
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.TAU;
            double speed = mainStar
                    ? 0.045D + random.nextDouble() * 0.045D
                    : 0.028D + random.nextDouble() * 0.026D;
            Vec3 vel = new Vec3(Math.cos(angle) * speed, 0.015D + random.nextDouble() * 0.032D, Math.sin(angle) * speed);
            particles.spawn(new Vector3(pos))
                    .setScale((mainStar ? 0.075F : 0.048F) + random.nextFloat() * 0.03F)
                    .setAlpha(mainStar ? 0.78F : 0.56F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .color(FXColorFunction.constant(i == 0 ? ColorWrapper.WHITE : tint))
                    .setMotion(new Vector3(vel))
                    .setMaxAge(7 + random.nextInt(5));
        }
    }

    public record StarSeed(Vec3 position, double radius, boolean mainStar) {}

    private enum Phase {
        WAITING,
        HOMING,
        ORBITING,
        DARTING,
        ASCENDING,
        FADING
    }

    private static class ReturningStar {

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
            this.orbitSpeed = (mainStar ? 0.085F : 0.105F) * (sideSign > 0.0D ? 1.0F : -1.0F);
            this.orbitRadius = mainStar ? 0.88D : 0.70D + (orbitAngleSeed % 0.24D);
            this.orbitHeight = mainStar ? 1.42D : 1.15D + (orbitAngleSeed % 0.28D);
            this.orbitTilt = (float) ((sideSign > 0.0D ? 0.24D : -0.24D) + (mainStar ? 0.08D : 0.0D));
            this.phaseOrigin = startPos;
            this.lastWorldTarget = startPos;
        }

        private boolean tick(ClientLevel level, long now, Player localPlayer) {
            Player absorber = level.getEntity(this.absorberId) instanceof Player player && player.isAlive()
                    ? player
                    : null;
            if (absorber != null) {
                this.lastWorldTarget = absorberChest(absorber, 1.0F);
            }

            switch (this.phase) {
                case WAITING -> {
                    if (now >= this.launchTick) {
                        this.phase = Phase.HOMING;
                        this.phaseStartTick = now;
                    }
                    return true;
                }
                case HOMING -> {
                    if (absorber == null) {
                        this.beginAscend(null, now);
                        return true;
                    }
                    if (now - this.phaseStartTick >= this.flightTicks) {
                        if (WhereStarsReturnHandler.hasCharm(absorber) && poolIsFull(absorber, this.mainStar)) {
                            if (countOrbiting(this.absorberId) >= WhereStarsReturnHandler.MAX_ORBITING) {
                                evictOldestOrbiting(this.absorberId, absorber, now);
                            }
                            this.phaseOrigin = this.sampleHomingCurve(this.lastWorldTarget, 1.0F);
                            this.phase = Phase.ORBITING;
                            this.phaseStartTick = now;
                            this.orbitExpiresAt = now + WhereStarsReturnHandler.ORBIT_HOLD_TICKS;
                        } else {
                            this.completeAbsorption(absorber, now, level.random, absorber == localPlayer, false);
                        }
                    }
                    return true;
                }
                case ORBITING -> {
                    if (absorber == null || !WhereStarsReturnHandler.hasCharm(absorber) || now >= this.orbitExpiresAt) {
                        this.beginAscend(absorber, now);
                        return true;
                    }
                    if (!poolIsFull(absorber, this.mainStar)) {
                        this.beginDart(absorber, now);
                        return true;
                    }
                    return true;
                }
                case DARTING -> {
                    if (absorber == null) {
                        this.phase = Phase.FADING;
                        this.phaseStartTick = now;
                        this.fadedFromDart = true;
                        return true;
                    }
                    if (now - this.phaseStartTick >= DART_TICKS) {
                        this.completeAbsorption(absorber, now, level.random, absorber == localPlayer, true);
                    }
                    return true;
                }
                case ASCENDING -> {
                    return now - this.phaseStartTick < ASCEND_TICKS;
                }
                case FADING -> {
                    return now - this.phaseStartTick < FADE_TICKS;
                }
            }
            return false;
        }

        private void beginDart(Player absorber, long now) {
            float orbitAge = now - this.phaseStartTick;
            this.phaseOrigin = this.sampleOrbitBlended(absorber, orbitAge, 1.0F);
            this.phase = Phase.DARTING;
            this.phaseStartTick = now;
        }

        private void beginAscend(Player absorber, long now) {
            if (this.phase == Phase.ORBITING && absorber != null) {
                float orbitAge = now - this.phaseStartTick;
                this.phaseOrigin = this.sampleOrbitBlended(absorber, orbitAge, 1.0F);
                Vec3 prev = this.sampleOrbitBlended(absorber, Math.max(0.0F, orbitAge - 0.5F), 1.0F);
                Vec3 tangent = this.phaseOrigin.subtract(prev).scale(2.0D);
                this.ascendHorizVel = new Vec3(tangent.x, 0.0D, tangent.z);
                if (this.ascendHorizVel.lengthSqr() > 0.025D) {
                    this.ascendHorizVel = this.ascendHorizVel.normalize().scale(0.15D);
                }
            } else if (this.phase == Phase.HOMING) {
                float u = Mth.clamp((now - this.phaseStartTick) / (float) this.flightTicks, 0.0F, 1.0F);
                this.phaseOrigin = this.sampleHomingCurve(this.lastWorldTarget, u);
                Vec3 prev = this.sampleHomingCurve(this.lastWorldTarget, Math.max(0.0F, u - 0.05F));
                Vec3 tangent = this.phaseOrigin.subtract(prev);
                this.ascendHorizVel = tangent.lengthSqr() > 1.0E-5D
                        ? new Vec3(tangent.x, 0.0D, tangent.z).normalize().scale(0.12D)
                        : Vec3.ZERO;
            } else {
                this.ascendHorizVel = Vec3.ZERO;
            }
            this.phase = Phase.ASCENDING;
            this.phaseStartTick = now;
        }

        private void completeAbsorption(Player absorber, long now, RandomSource random, boolean local, boolean fromDart) {
            this.phase = Phase.FADING;
            this.phaseStartTick = now;
            this.fadedFromDart = fromDart;
            Vec3 motePos = local
                    ? absorber.position().add(0.0D, absorber.getBbHeight() * 0.55D, 0.0D)
                    : absorberChest(absorber, 1.0F);
            spawnAbsorbMotes(motePos, this.glowColor, this.mainStar, random);
            if (this.mainStar) {
                if (RIPPLES.size() >= MAX_RIPPLES) {
                    RIPPLES.removeFirst();
                }
                RIPPLES.add(new AbsorptionRipple(this.absorberId, this.glowColor, now));
            }
        }

        private Vec3 sampleHomingCurve(Vec3 target, float t) {
            float u = t * t * (3.0F - 2.0F * t);
            float inv = 1.0F - u;
            Vec3 toTarget = target.subtract(this.startPos);
            double dist = toTarget.length();
            Vec3 side = dist > 1.0E-4D
                    ? new Vec3(-toTarget.z, 0.0D, toTarget.x).normalize().scale(this.sideSign * Math.min(1.8D, dist * 0.16D))
                    : Vec3.ZERO;
            Vec3 ctrl1 = this.startPos.add(this.launchOffset).add(side.scale(0.55D));
            Vec3 ctrl2 = target.add(side).add(0.0D, this.mainStar ? 0.65D : 0.30D, 0.0D);
            return this.startPos.scale(inv * inv * inv)
                    .add(ctrl1.scale(3.0F * inv * inv * u))
                    .add(ctrl2.scale(3.0F * inv * u * u))
                    .add(target.scale(u * u * u));
        }

        private Vec3 sampleOrbitPos(Vec3 playerBase, float age) {
            float angle = this.orbitAngleSeed + age * this.orbitSpeed;
            double x = Math.cos(angle) * this.orbitRadius;
            double z = Math.sin(angle) * this.orbitRadius;
            double y = this.orbitHeight + Math.sin(angle + this.orbitTilt) * 0.22D + Math.sin(age * 0.14F) * 0.05D;
            return playerBase.add(x, y, z);
        }

        private Vec3 sampleOrbitBlended(Player player, float age, float partial) {
            Vec3 orbitPos = this.sampleOrbitPos(player.getPosition(partial), age);
            float blend = Mth.clamp(age / 6.0F, 0.0F, 1.0F);
            return blend >= 1.0F ? orbitPos : this.phaseOrigin.lerp(orbitPos, blend * blend * (3.0F - 2.0F * blend));
        }

        private Vec3 sampleAscendPos(float age) {
            double horizFactor = (1.0D - Math.exp(-0.14D * age)) / 0.14D;
            double yRise = 0.045D * age + 0.0042D * age * age;
            return this.phaseOrigin.add(this.ascendHorizVel.scale(horizFactor)).add(0.0D, yRise, 0.0D);
        }

        private Vec3 resolveTarget(Player absorber, Vec3 cameraPos, Vec3 right, Vec3 up, Vec3 forward,
                                   float partial, boolean localFirstPerson) {
            if (absorber == null) {
                return this.lastWorldTarget;
            }
            return localFirstPerson
                    ? firstPersonTarget(cameraPos, right, up, forward)
                    : absorberChest(absorber, partial);
        }

        private void render(ClientLevel level, VertexConsumer lights, VertexConsumer ribbons,
                            Vec3 cameraPos, Vec3 right, Vec3 up, Vec3 forward,
                            long now, float partial, boolean localFirstPerson) {
            Player absorber = level.getEntity(this.absorberId) instanceof Player player && player.isAlive()
                    ? player
                    : null;
            float span = this.mainStar ? MAIN_HOMING_TRAIL_SPAN : HOMING_TRAIL_SPAN;

            switch (this.phase) {
                case WAITING -> {
                    float bob = Mth.sin((now - this.launchTick + partial) * 0.25F) * 0.02F;
                    Vec3 rel = this.startPos.add(0.0D, bob, 0.0D).subtract(cameraPos);
                    double drawRadius = this.baseRadius * (this.mainStar ? 1.28D : 0.92D);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, this.glowColor, 1.0F,
                            this.mainStar ? 0.72F : 0.40F);
                }
                case HOMING -> {
                    Vec3 target = this.resolveTarget(absorber, cameraPos, right, up, forward, partial, localFirstPerson);
                    float u = Mth.clamp((now - this.phaseStartTick + partial) / (float) this.flightTicks, 0.0F, 1.0F);
                    Vec3 head = this.sampleHomingCurve(target, u);
                    float alpha = localFirstPerson && u > 0.76F
                            ? Mth.clamp(1.0F - (u - 0.76F) / 0.24F, 0.0F, 1.0F)
                            : 1.0F;
                    Vec3 rel = head.subtract(cameraPos);
                    alpha *= this.nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailU = Math.max(0.0F, u - span);
                    if (u - tailU > 0.005F) {
                        List<Vec3> points = new ArrayList<>(TRAIL_SAMPLES + 1);
                        for (int i = 0; i <= TRAIL_SAMPLES; i++) {
                            float sampleU = Mth.lerp(i / (float) TRAIL_SAMPLES, u, tailU);
                            points.add(this.sampleHomingCurve(target, sampleU).subtract(cameraPos));
                        }
                        this.drawAnalyticalRibbon(ribbons, points, right, alpha, localFirstPerson);
                    }
                    double drawRadius = this.baseRadius * (this.mainStar ? 1.28D : 0.92D);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, this.glowColor, alpha,
                            this.mainStar ? 0.58F : 0.24F);
                }
                case ORBITING -> {
                    if (absorber == null) return;
                    float age = (now - this.phaseStartTick) + partial;
                    Vec3 playerBase = absorber.getPosition(partial);
                    Vec3 head = this.sampleOrbitBlended(absorber, age, partial);
                    Vec3 rel = head.subtract(cameraPos);
                    float alpha = this.nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailAge = Math.max(0.0F, age - ORBIT_TRAIL_TICKS);
                    if (age - tailAge > 0.15F) {
                        List<Vec3> points = new ArrayList<>(TRAIL_SAMPLES + 1);
                        for (int i = 0; i <= TRAIL_SAMPLES; i++) {
                            float sampleAge = Mth.lerp(i / (float) TRAIL_SAMPLES, age, tailAge);
                            Vec3 point = sampleAge < 6.0F
                                    ? this.phaseOrigin.lerp(this.sampleOrbitPos(playerBase, sampleAge),
                                            smoothstep(sampleAge / 6.0F))
                                    : this.sampleOrbitPos(playerBase, sampleAge);
                            points.add(point.subtract(cameraPos));
                        }
                        this.drawAnalyticalRibbon(ribbons, points, right, alpha * 0.85F, localFirstPerson);
                    }
                    float breathe = 0.5F + 0.5F * Mth.sin(age * 0.22F + this.orbitAngleSeed);
                    float flare = (this.mainStar ? 0.45F : 0.20F) + 0.20F * breathe;
                    double drawRadius = this.baseRadius * (this.mainStar ? 1.28D : 0.92D);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, this.glowColor, alpha, flare);
                }
                case DARTING -> {
                    Vec3 target = this.resolveTarget(absorber, cameraPos, right, up, forward, partial, localFirstPerson);
                    float u = Mth.clamp((now - this.phaseStartTick + partial) / (float) DART_TICKS, 0.0F, 1.0F);
                    Vec3 head = this.phaseOrigin.lerp(target, u * u);
                    float alpha = (1.0F - u * 0.72F)
                            * this.nearCameraFade(head.subtract(cameraPos), forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailU = Math.max(0.0F, u - 0.55F);
                    if (u - tailU > 0.01F) {
                        List<Vec3> points = new ArrayList<>(8);
                        for (int i = 0; i <= 7; i++) {
                            float sampleU = Mth.lerp(i / 7.0F, u, tailU);
                            points.add(this.phaseOrigin.lerp(target, sampleU * sampleU).subtract(cameraPos));
                        }
                        this.drawAnalyticalRibbon(ribbons, points, right, alpha, localFirstPerson);
                    }
                    double drawRadius = this.baseRadius * (this.mainStar ? 1.28D : 0.92D);
                    ConstellationRenderer.star(lights, head.subtract(cameraPos), right, up, drawRadius,
                            this.glowColor, alpha, this.mainStar ? 0.55F : 0.25F);
                }
                case ASCENDING -> {
                    float age = (now - this.phaseStartTick) + partial;
                    float progress = Mth.clamp(age / (float) ASCEND_TICKS, 0.0F, 1.0F);
                    float alpha = (1.0F - progress) * (1.0F - progress);
                    if (alpha <= 0.01F) return;
                    Vec3 head = this.sampleAscendPos(age);
                    Vec3 rel = head.subtract(cameraPos);
                    alpha *= this.nearCameraFade(rel, forward, localFirstPerson);
                    if (alpha <= 0.01F) return;

                    float tailAge = Math.max(0.0F, age - ASCEND_TRAIL_TICKS);
                    if (age - tailAge > 0.15F) {
                        List<Vec3> points = new ArrayList<>(10);
                        for (int i = 0; i <= 9; i++) {
                            float sampleAge = Mth.lerp(i / 9.0F, age, tailAge);
                            points.add(this.sampleAscendPos(sampleAge).subtract(cameraPos));
                        }
                        this.drawAnalyticalRibbon(ribbons, points, right, alpha * 0.78F, localFirstPerson);
                    }
                    double drawRadius = this.baseRadius * (this.mainStar ? 1.24D : 0.90D) * (1.0D - 0.35D * progress);
                    ConstellationRenderer.star(lights, rel, right, up, drawRadius, this.glowColor, alpha,
                            (this.mainStar ? 0.45F : 0.20F) * (1.0F - progress));
                }
                case FADING -> {
                    float fadeProgress = Mth.clamp((now - this.phaseStartTick + partial) / (float) FADE_TICKS, 0.0F, 1.0F);
                    float remain = 1.0F - fadeProgress;
                    if (remain <= 0.02F) return;
                    Vec3 target = this.resolveTarget(absorber, cameraPos, right, up, forward, partial, localFirstPerson);
                    float tailSpan = (this.fadedFromDart ? 0.50F : span) * remain;
                    float tailU = Math.max(0.0F, 1.0F - tailSpan);
                    if (1.0F - tailU <= 0.005F) return;
                    List<Vec3> points = new ArrayList<>(10);
                    for (int i = 0; i <= 9; i++) {
                        float sampleU = Mth.lerp(i / 9.0F, 1.0F, tailU);
                        Vec3 point = this.fadedFromDart
                                ? this.phaseOrigin.lerp(target, sampleU * sampleU)
                                : this.sampleHomingCurve(target, sampleU);
                        points.add(point.subtract(cameraPos));
                    }
                    this.drawAnalyticalRibbon(ribbons, points, right,
                            remain * remain * (localFirstPerson ? 0.45F : 0.85F), localFirstPerson);
                }
            }
        }

        private float nearCameraFade(Vec3 rel, Vec3 forward, boolean localFirstPerson) {
            if (!localFirstPerson || rel.lengthSqr() >= 1.8D) return 1.0F;
            float clearance = RadiancePrismEffects.sightOpacity(rel, forward, this.baseRadius * 2.2D);
            return Mth.lerp(Mth.clamp((float) (rel.lengthSqr() / 1.8D), 0.0F, 1.0F),
                    Mth.lerp(clearance, 0.15F, 1.0F), 1.0F);
        }

        private void drawAnalyticalRibbon(VertexConsumer ribbons, List<Vec3> points, Vec3 fallbackRight,
                                          float alpha, boolean localFirstPerson) {
            if (points.size() < 2 || alpha <= 0.02F) return;
            double maxWidth = (this.mainStar ? 0.042D : 0.023D) * (localFirstPerson ? 0.76D : 1.0D);
            Vec3 prev = points.getFirst();
            Vec3 prevSide = ribbonSide(prev, points.get(1).subtract(prev), fallbackRight);
            float prevLife = 1.0F;
            int total = points.size() - 1;
            for (int i = 1; i < points.size(); i++) {
                Vec3 curr = points.get(i);
                if (curr.distanceToSqr(prev) < 1.0E-7D) continue;
                Vec3 next = points.get(Math.min(i + 1, total));
                Vec3 tangent = next.subtract(prev);
                Vec3 side = ribbonSide(curr, tangent.lengthSqr() > 1.0E-7D ? tangent : curr.subtract(prev), fallbackRight);
                if (side.dot(prevSide) < 0.0D) {
                    side = side.scale(-1.0D);
                }
                float life = 1.0F - (float) i / total;
                float startAlpha = alpha * prevLife * prevLife * (this.mainStar ? 0.56F : 0.42F);
                float endAlpha = alpha * life * life * (this.mainStar ? 0.56F : 0.42F);
                StarRainTrail.strip(ribbons, prev, curr, prevSide.scale(maxWidth * prevLife),
                        side.scale(maxWidth * life), this.glowColor, startAlpha, endAlpha);
                StarRainTrail.strip(ribbons, prev, curr, prevSide.scale(maxWidth * 0.34D * prevLife),
                        side.scale(maxWidth * 0.34D * life), 0xFFFFFF, startAlpha * 0.85F, endAlpha * 0.85F);
                prev = curr;
                prevSide = side;
                prevLife = life;
            }
        }

        private static Vec3 absorberChest(Player player, float partial) {
            return player.getPosition(partial).add(0.0D, player.getBbHeight() * 0.62D, 0.0D);
        }

        private static Vec3 firstPersonTarget(Vec3 cameraPos, Vec3 right, Vec3 up, Vec3 forward) {
            return cameraPos.add(forward.scale(0.55D)).subtract(right.scale(0.46D)).subtract(up.scale(0.38D));
        }

        private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 fallback) {
            Vec3 side = tangent.cross(point).normalize();
            return side.lengthSqr() == 0.0D ? fallback : side;
        }

        private static float smoothstep(float x) {
            float t = Mth.clamp(x, 0.0F, 1.0F);
            return t * t * (3.0F - 2.0F * t);
        }
    }

    private record AbsorptionRipple(int absorberId, int glowColor, long started) {

        private void render(ClientLevel level, VertexConsumer ribbons, Vec3 cameraPos, long now, float partial) {
            if (!(level.getEntity(this.absorberId) instanceof Player player) || !player.isAlive()) return;
            float prog = Mth.clamp((now - this.started + partial) / (float) RIPPLE_TICKS, 0.0F, 1.0F);
            if (prog >= 1.0F) return;
            float ease = 1.0F - (1.0F - prog) * (1.0F - prog);
            float fade = (1.0F - prog) * (1.0F - prog) * 0.48F;
            double radius = 0.38D + ease * 0.92D;
            Vec3 center = player.getPosition(partial).add(0.0D, 0.14D + prog * 0.18D, 0.0D).subtract(cameraPos);
            Vec3 prevDir = new Vec3(1.0D, 0.0D, 0.0D);
            for (int i = 1; i <= RIPPLE_SEGMENTS; i++) {
                double angle = i * Math.TAU / RIPPLE_SEGMENTS;
                Vec3 nextDir = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
                StarRainTrail.strip(ribbons,
                        center.add(prevDir.scale(radius)),
                        center.add(nextDir.scale(radius)),
                        prevDir.scale(0.022D), nextDir.scale(0.022D),
                        this.glowColor, fade, fade);
                prevDir = nextDir;
            }
        }
    }
}
