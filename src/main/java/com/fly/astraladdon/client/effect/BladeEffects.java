package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXCollisionFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXScaleFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.fly.astraladdon.common.attunement.BladeCombatStats.FORNAX_DESCENT_TICKS;
import static com.fly.astraladdon.common.attunement.BladeCombatStats.HOROLOGIUM_TICKS;
import static com.fly.astraladdon.common.attunement.BladeCombatStats.STARFIRE_REFRESH_TICKS;

public final class BladeEffects {
    private static final ColorWrapper FORNAX_CORE = ColorWrapper.of(255, 202, 115);
    private static final ColorWrapper OCTANS_ICE = ColorWrapper.of(168, 230, 255);
    private static final ColorWrapper EVORSIO_CORE = ColorWrapper.of(255, 187, 139);
    private static final ColorWrapper CLOCK_MARK = ColorWrapper.of(224, 153, 255);
    private static final ColorWrapper WARD_GOLD = ColorWrapper.of(255, 215, 112);
    private static final ColorWrapper LEECH_GREEN = ColorWrapper.of(120, 255, 144);
    private static final ColorWrapper CLEAVE_PLATINUM = ColorWrapper.of(255, 244, 206);
    private static final ColorWrapper CLEAVE_WHITE = ColorWrapper.of(232, 244, 255);
    private static final ColorWrapper CLEAVE_GRAVITY = ColorWrapper.of(156, 214, 255);
    private static final ColorWrapper RIFT_VOID = ColorWrapper.of(108, 54, 255);
    private static final ColorWrapper RIFT_CORE = ColorWrapper.of(226, 206, 255);
    private static final ColorWrapper RIFT_DEEP = ColorWrapper.of(52, 28, 132);
    private static final Map<LivingEntity, Long> WARD_FEEDBACK = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> LEECH_FEEDBACK = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> PIERCE_FEEDBACK = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> BURNING = new HashMap<>();
    private static final Map<Integer, HorologiumRing> HOROLOGIUM_RINGS = new HashMap<>();
    private static ClientLevel effectLevel;

    private BladeEffects() {}

    public static ColorWrapper color(BladeAttunement star) {
        return star.constellation().getConstellationColor();
    }

    public static int rgb(BladeAttunement star) {
        return color(star).getColor() & 0xFFFFFF;
    }

    public static void play(BladeVisualEffect effect, RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Entity entity = level.getEntity(effect.entityId());
        Entity blade = level.getEntity(effect.bladeId());
        LivingEntity target = entity instanceof LivingEntity living && living.isAlive() ? living : null;
        switch (effect.kind()) {
            case ARMOR_PIERCE -> {
                if (!(blade instanceof AstralBladeEntity astral && astral.isEcho())) {
                    BladeStrikeTrail.pulse(effect.bladeId(), BladeAttunement.EVORSIO);
                }
                if (target == null || feedbackReady(PIERCE_FEEDBACK, target, 3)) {
                    armorShards(effect.position(), blade, random);
                }
            }
            case ECHO_SHATTER -> {
                BladeStrikeTrail.onEchoShatter(level, effect.entityId(), effect.bladeId() == effect.entityId(), effect.position());
                echoShatter(effect.position(), random);
            }
            case WARD_GAIN -> {
                BladeStrikeTrail.pulse(effect.bladeId(), BladeAttunement.ARMARA);
                if (target != null && feedbackReady(WARD_FEEDBACK, target, 6)) {
                    wardShield(target);
                }
            }
            case LEECH_GAIN -> {
                BladeStrikeTrail.pulse(effect.bladeId(), BladeAttunement.AEVITAS);
                if (target != null && feedbackReady(LEECH_FEEDBACK, target, 3)) {
                    leechMotes(effect.position(), target);
                }
            }
            case FORNAX_DESCENT -> {
                if (target != null) {
                    fornaxDescent(target);
                }
            }
            case FORNAX_IMPACT, STARFIRE_EMBERS -> {
                if (target != null) {
                    BURNING.put(target, level.getGameTime() + STARFIRE_REFRESH_TICKS + 2);
                    if (effect.kind() == BladeVisualEffect.Kind.FORNAX_IMPACT) fornaxImpact(target, random);
                }
            }
            case OCTANS_SLOW -> {
                if (target != null) {
                    octansParticles(target, random);
                }
            }
            case TIME_STOP -> BladeClientMarks.markTimeStop(level, effect.entityId());
            case HOROLOGIUM_DIAL -> {
                BladeStrikeTrail.pulse(effect.bladeId(), BladeAttunement.HOROLOGIUM);
                horologiumRing(effect.entityId(), effect.position(), effect.radius());
            }
            case BOOTES_LINK -> {
                BladeStrikeTrail.pulse(effect.bladeId(), BladeAttunement.BOOTES);
                if (target != null) {
                    BladeClientMarks.markChainTarget(level, target.getId(), effect.bladeId());
                    bootesLink(effect.position(), target, blade, effect.bladeId());
                }
            }
            case BOOTES_END -> BladeClientMarks.clearChainTarget(effect.entityId(), effect.bladeId());
            case TREASURE_SPARKLE -> BladeHighlightEffects.markTreasure(level, effect.entityId(), effect.position());
            case LUCERNA_HIT -> BladeHighlightEffects.markTarget(level, effect.entityId(), effect.position(),
                    blade instanceof AstralBladeEntity astral && astral.hasVisualAttunement(BladeAttunement.LUCERNA));
            case TRAIL_PULSE -> BladeStrikeTrail.pulseMask(effect.bladeId(), effect.entityId());
            case AERIAL_CLEAVE_CHARGE -> aerialCleaveCharge(effect.position(), effect.radius(), random);
            case AERIAL_CLEAVE_IMPACT -> aerialCleaveImpact(effect.position(), effect.radius(), random);
            case RIFT_DEPART -> {
                BladeStrikeTrail.breakTrail(effect.bladeId());
                voidRift(effect.position(), false, false, random);
            }
            case RIFT_ARRIVE -> {
                BladeStrikeTrail.breakTrail(effect.bladeId());
                voidRift(effect.position(), true, false, random);
            }
            case RIFT_VANISH -> {
                BladeStrikeTrail.breakTrail(effect.bladeId());
                voidRift(effect.position(), false, true, random);
            }
        }
    }

    private static boolean feedbackReady(Map<LivingEntity, Long> last, LivingEntity owner, int interval) {
        long now = owner.level().getGameTime();
        if (now < last.getOrDefault(owner, Long.MIN_VALUE)) {
            return false;
        }
        last.put(owner, now + interval);
        return true;
    }

    private static void armorShards(Vec3 center, Entity blade, RandomSource random) {
        Vec3 heading = blade == null ? Vec3.ZERO : blade.getViewVector(1F);
        ColorWrapper red = color(BladeAttunement.EVORSIO).brighter();
        double phase = random.nextDouble() * Math.TAU;
        for (int i = 0; i < 7; i++) {
            double angle = phase + Math.TAU * i / 7;
            Vec3 ray = new Vec3(Math.cos(angle), random.nextDouble() - 0.5, Math.sin(angle))
                    .scale(0.95 + random.nextDouble() * 0.55);
            var streak = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(center))
                    .setup(new Vector3(center.add(ray)), 0.105, 0.012);
            streak.color(FXColorFunction.constant(red)).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(5);
            streak.position((fx, pos, motion) -> new Vector3(center.add(ray.scale(fx.getAge() * 0.17))));
        }
        for (int i = 0; i < 15; i++) {
            Vector3 scatter = Vector3.random(random).normalize().multiply(0.12 + random.nextDouble() * 0.16);
            Vector3 motion = new Vector3(heading).multiply(0.06 + random.nextDouble() * 0.11).add(scatter);
            var shard = spark(new Vector3(center), motion, i % 3 == 0 ? EVORSIO_CORE : red,
                    0.13F + random.nextFloat() * 0.12F, 9 + random.nextInt(5));
            shard.setGravity(Vector3.y(-0.009));
            shard.collision(FXCollisionFunction.COLLIDE_WITH_BLOCKS);
        }
    }

    private static void echoShatter(Vec3 center, RandomSource random) {
        ColorWrapper pink = color(BladeAttunement.PELOTRIO);
        for (int i = 0; i < 7; i++) {
            Vector3 direction = Vector3.random(random).normalize();
            var mote = spark(new Vector3(center), direction.multiply(0.06 + random.nextDouble() * 0.10),
                    i % 3 == 0 ? pink.brighter() : pink, 0.06F + random.nextFloat() * 0.065F, 8 + random.nextInt(6));
            mote.setGravity(Vector3.y(-0.004));
            mote.collision(FXCollisionFunction.COLLIDE_WITH_BLOCKS);
        }
    }

    private static void wardShield(LivingEntity owner) {
        double forward = Math.toRadians(owner.getYRot()) + Math.PI / 2;
        Vector3 center = new Vector3(owner.position()).addY(owner.getBbHeight() * 0.6);
        for (int i = 0; i < 9; i++) {
            double edge = (i - 4) / 4.0;
            Vector3 at = wardPoint(center, forward, edge, 0);
            var mote = spark(at, new Vector3(), WARD_GOLD, i == 4 ? 0.17F : 0.105F, 8);
            mote.position((fx, pos, motion) -> wardPoint(
                    new Vector3(owner.position()).addY(owner.getBbHeight() * 0.6), forward, edge, fx.getAge() / 8.0));
        }
    }

    private static Vector3 wardPoint(Vector3 center, double forward, double edge, double progress) {
        double angle = forward + edge * Mth.lerp(progress, 1.15, 0.68);
        double radius = Mth.lerp(progress, 0.92, 0.64);
        return center.copy().add(Math.cos(angle) * radius, 0.24 * (1 - edge * edge), Math.sin(angle) * radius);
    }

    private static void leechMotes(Vec3 origin, LivingEntity owner) {
        for (int i = 0; i < 5; i++) {
            int travel = 6 + i;
            var mote = spark(new Vector3(origin), new Vector3(), LEECH_GREEN, i == 0 ? 0.14F : 0.075F, travel + 4);
            mote.alpha((fx, alpha, partial) -> alpha * Mth.clamp((travel + 4 - fx.getAge() - partial) / 4F, 0F, 1F));
            mote.position((fx, previous, motion) -> {
                double progress = Mth.clamp(fx.getAge() / (double) travel, 0, 1);
                Vec3 end = owner.position().add(0, owner.getBbHeight() * 0.55, 0);
                return new Vector3(origin.lerp(end, progress)).addY(Math.sin(progress * Math.PI) * 0.42);
            });
        }
    }

    private static void fornaxDescent(LivingEntity target) {
        double height = Mth.clamp(target.getBbHeight() * 5.0, 9.0, 18.0);
        double width = Mth.clamp(target.getBbWidth() * 1.15, 0.6, 1.65);
        fallingBeam(target, height, width, color(BladeAttunement.FORNAX), 0.8F);
        fallingBeam(target, height, width * 0.35, FORNAX_CORE, 0.95F);
    }

    private static void fallingBeam(LivingEntity target, double height, double width, ColorWrapper tint, float opacity) {
        Vector3 feet = new Vector3(target.position());
        double leadingEdge = height - 0.8;
        var beam = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(feet.copy().addY(leadingEdge))
                .setup(feet.addY(height), width * 0.8, width);
        beam.setAlpha(opacity)
                .color(FXColorFunction.constant(tint))
                .alpha((fx, alpha, partial) -> {
                    float age = fx.getAge() + partial;
                    float descent = Mth.clamp(age / FORNAX_DESCENT_TICKS, 0F, 1F);
                    float afterglow = 1.0F - Mth.clamp((age - FORNAX_DESCENT_TICKS - 1) / 8.0F, 0F, 1F);
                    return alpha * Mth.lerp(descent * descent, 0.42F, 1.0F) * afterglow;
                })
                .setMaxAge(FORNAX_DESCENT_TICKS + 9);
        beam.position((fx, pos, motion) -> {
            double progress = Mth.clamp(fx.getAge() / (double) FORNAX_DESCENT_TICKS, 0, 1);
            double tip = Mth.lerp(progress * progress, leadingEdge, target.getBbHeight() * 0.25);
            return new Vector3(target.position()).addY(tip);
        });
        beam.toPosition((fx, pos, motion) -> new Vector3(target.position()).addY(height));
    }

    private static void fornaxImpact(LivingEntity target, RandomSource random) {
        ColorWrapper red = color(BladeAttunement.FORNAX);
        double radius = Mth.clamp(target.getBbWidth() * 0.5, 0.3, 0.9);
        double phase = random.nextDouble() * Math.TAU;
        Vector3 feet = new Vector3(target.position()).addY(0.17);
        for (int i = 0; i < 12; i++) {
            double angle = phase + i * Math.TAU / 12;
            Vector3 direction = new Vector3(Math.cos(angle), 0, Math.sin(angle));
            Vector3 position = feet.copy().add(direction.copy().multiply(radius));
            Vector3 motion = direction.multiply(0.10 + random.nextDouble() * 0.13).addY(0.025);
            spark(position, motion, i % 4 == 0 ? FORNAX_CORE : red,
                    0.11F + random.nextFloat() * 0.13F, 11 + random.nextInt(7));
        }
        starfireEmbers(target, random, 6);
    }

    public static void clear() {
        effectLevel = null;
        BURNING.clear();
        HOROLOGIUM_RINGS.clear();
        WARD_FEEDBACK.clear();
        LEECH_FEEDBACK.clear();
        PIERCE_FEEDBACK.clear();
        BladeRiftEffects.clear();
    }

    public static void tick(ClientLevel level) {
        if (effectLevel != level) {
            clear();
            effectLevel = level;
        }
        if (level == null) {
            return;
        }
        HOROLOGIUM_RINGS.values().removeIf(HorologiumRing::expired);
        // One emitter per victim, renewed by the server even when multiple owners or echoes hit it.
        if (BURNING.isEmpty() || Minecraft.getInstance().isPaused()) return;
        long now = level.getGameTime();
        var iterator = BURNING.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            LivingEntity target = entry.getKey();
            if (target.level() != level || !target.isAlive() || target.isInWaterOrRain() || now >= entry.getValue()) {
                iterator.remove();
            } else if ((now + target.getId()) % 2 == 0) {
                starfireEmbers(target, level.getRandom(), 2);
            }
        }
    }

    private static void starfireEmbers(LivingEntity target, RandomSource random, int count) {
        ColorWrapper red = color(BladeAttunement.FORNAX);
        double radius = target.getBbWidth() * 0.55 + 0.09;
        double height = Mth.clamp(target.getBbHeight(), 0.65, 3.0);
        double phase = random.nextDouble() * Math.TAU;
        for (int i = 0; i < count; i++) {
            double angle = phase + i * Math.TAU / count;
            double y = height * (0.07 + random.nextDouble() * 0.35);
            boolean core = i % 2 == 1;
            Vector3 start = new Vector3(target.position()).add(radius * Math.cos(angle), y, radius * Math.sin(angle));
            var flame = spark(start, new Vector3(), core ? FORNAX_CORE : red,
                    core ? 0.18F : 0.30F + random.nextFloat() * 0.10F, 13 + random.nextInt(5));
            flame.setAlpha(1F).alpha((fx, alpha, partial) ->
                    alpha * Mth.clamp((fx.getMaxAge() - fx.getAge() - partial) / 6F, 0F, 1F));
            flame.scale((fx, scale, partial) -> scale * (1F - 0.65F * (fx.getAge() + partial) / fx.getMaxAge()));
            flame.position((fx, pos, motion) -> {
                if (!target.isAlive() || target.isInWaterOrRain()) {
                    fx.requestRemoval();
                    return pos;
                }
                double t = fx.getAge() / (double) fx.getMaxAge();
                double twist = angle + 0.50 * t + 0.11 * Math.sin(8 * t);
                double r = radius * (1 - 0.2 * t);
                return new Vector3(target.position()).add(r * Math.cos(twist),
                        y + height * t * (core ? 0.9 : 0.68), r * Math.sin(twist));
            });
        }
    }

    private static void octansParticles(LivingEntity target, RandomSource random) {
        ColorWrapper blue = color(BladeAttunement.OCTANS);
        double phase = (target.level().getGameTime() % 80) * Math.TAU / 80;
        double radius = target.getBbWidth() * 0.6 + 0.22;
        double height = Mth.clamp(target.getBbHeight() * 0.22, 0.18, 0.60);
        for (int i = 0; i < 6; i++) {
            double angle = phase + i * Math.TAU / 6;
            Vector3 start = new Vector3(target.position()).add(radius * Math.cos(angle), height, radius * Math.sin(angle));
            var ice = spark(start, new Vector3(), i % 3 == 0 ? OCTANS_ICE : blue, i % 3 == 0 ? 0.23F : 0.18F, 15);
            ice.setAlpha(1F);
            ice.position((fx, pos, motion) -> {
                if (!target.isAlive()) fx.requestRemoval();
                double a = angle + fx.getAge() * 0.025;
                return new Vector3(target.position()).add(radius * Math.cos(a),
                        height * (1 - 0.045 * fx.getAge()), radius * Math.sin(a));
            });
        }
        double a = random.nextDouble() * Math.TAU;
        Vector3 frost = new Vector3(target.position()).add(radius * Math.cos(a), height + 0.42, radius * Math.sin(a));
        spark(frost, Vector3.y(-0.035), OCTANS_ICE, 0.19F, 13).scale(FXScaleFunction.SHRINK);
        Vec3 previous = target.getPosition(0.0F);
        if (previous.distanceToSqr(target.position()) > 0.003) {
            spark(new Vector3(previous).addY(0.10), Vector3.y(0.012), blue, 0.16F, 11);
        }
    }

    private record HorologiumRing(Vec3 center, float radius, List<VFXFacingParticle> points) {
        boolean expired() {
            return points.stream().allMatch(VFXFacingParticle::canRemove);
        }

        void refresh() {
            // Age drives the first four ticks of expansion. Extend only the expiry.
            for (var point : points) {
                point.setMaxAge(point.getAge() + HOROLOGIUM_TICKS);
            }
        }
    }

    private static void horologiumRing(int victimId, Vec3 position, float radius) {
        var previous = HOROLOGIUM_RINGS.get(victimId);
        boolean expand = true;
        if (previous != null && !previous.expired()) {
            // Keep the original center so small displacements accumulate across hits,
            // and never shrink an active ring when White (1-layer) hits a target frozen by Dark (3-layer sky).
            if (previous.center().distanceToSqr(position) <= 1.0) {
                if (radius <= previous.radius()) {
                    previous.refresh();
                    return;
                }
                // A larger focus or resonance expands an active ring without replaying the pulse.
                position = previous.center();
                expand = false;
            }
            previous.points().forEach(VFXFacingParticle::requestRemoval);
        }

        Vector3 center = new Vector3(position);
        ColorWrapper violet = color(BladeAttunement.HOROLOGIUM);
        // The original 4-block ring had 12 large/small pairs. Round in pairs to keep the seam even.
        int count = 2 * Math.max(1, Math.round(radius * 3F));
        var points = new ArrayList<VFXFacingParticle>(count);
        for (int i = 0; i < count; i++) {
            double angle = i * Math.TAU / count;
            boolean large = i % 2 == 0;
            points.add(ringPoint(center, angle, radius, large ? CLOCK_MARK : violet, large ? 0.13F : 0.08F, expand));
        }
        HOROLOGIUM_RINGS.put(victimId, new HorologiumRing(position, radius, points));
    }

    private static VFXFacingParticle ringPoint(Vector3 center, double angle, double radius, ColorWrapper tint,
                                               float scale, boolean expand) {
        Vector3 offset = new Vector3(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        Vector3 rim = center.copy().add(offset);
        var star = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                .spawn(expand ? center.copy().add(offset.copy().multiply(0.2)) : rim);
        if (expand) {
            star.position((fx, pos, motion) -> fx.getAge() >= 4 ? rim
                    : center.copy().add(offset.copy().multiply(0.2 + fx.getAge() * 0.2)));
        }
        star.setScale(scale)
                .setAlpha(0.9F)
                .alpha((fx, alpha, partial) -> fx.isRemovalRequested() ? 0F
                        : alpha * Mth.clamp((fx.getMaxAge() - fx.getAge() - partial) / 7F, 0F, 1F))
                .color(FXColorFunction.constant(tint))
                .setMaxAge(HOROLOGIUM_TICKS);
        return star;
    }

    public static void timeStopParticle(Entity entity, RandomSource random) {
        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                .spawn(Vector3.randomInAABB(entity.getBoundingBox(), random))
                .color(FXColorFunction.constant(color(BladeAttunement.HOROLOGIUM)))
                .alpha(FXAlphaFunction.FADE_OUT)
                .setScale(0.15F + random.nextFloat() * 0.16F)
                .setMaxAge(23 + random.nextInt(15));
    }

    private static void bootesLink(Vec3 origin, LivingEntity target, Entity blade, int bladeId) {
        Vec3 end = target.getBoundingBox().getCenter();
        Vec3 path = end.subtract(origin);
        double length = path.length();
        ColorWrapper tint = color(BladeAttunement.BOOTES);
        if (length > 0.1) {
            var link = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER).spawn(new Vector3(origin))
                    .setup(new Vector3(origin.lerp(end, Math.min(1, 0.6 / length))), 0.06, 0.125);
            link.toPosition((fx, pos, motion) -> {
                if (!BladeClientMarks.isChainTarget(target.getId(), bladeId)) {
                    return pos;
                }
                double travelled = blade == null ? fx.getAge() + 0.6
                        : Math.max(0.6, blade.position().subtract(origin).dot(path) / length + 0.55);
                return new Vector3(origin.lerp(target.getBoundingBox().getCenter(), Mth.clamp(travelled / length, 0.05, 1)));
            });
            link.setAlpha(0.85F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(9);
            var tip = spark(link.getToPos(), new Vector3(), tint.brighter(), 0.13F, 8);
            tip.position((fx, pos, motion) -> link.getToPos());
        }
    }

    private static void aerialCleaveCharge(Vec3 apex, float radius, RandomSource random) {
        Vector3 top = new Vector3(apex);
        Vec3 ground = apex.subtract(0.0, 5.5, 0.0);
        double pullRadius = radius + 5.0;

        // Celestial guide column anchoring the elevated sword to the ground impact center.
        var guide = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(ground).addY(0.15))
                .setup(top, 0.36, 0.56);
        guide.color(FXColorFunction.constant(CLEAVE_PLATINUM))
                .setAlpha(0.58F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(8);
        var coreGuide = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(ground).addY(0.15))
                .setup(top, 0.14, 0.22);
        coreGuide.color(FXColorFunction.constant(ColorWrapper.WHITE))
                .setAlpha(0.75F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(8);

        // Ground gravity singularity core at the cleave center.
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(ground).addY(0.32))
                .color(FXColorFunction.constant(CLEAVE_PLATINUM))
                .setScale(1.15F)
                .setAlpha(0.88F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(7);

        // 6.0-block ground telegraph star-ring subtly contracting & brightening before impact.
        int ringCount = 28;
        double ringPhase = random.nextDouble() * Math.TAU;
        for (int i = 0; i < ringCount; i++) {
            double angle = ringPhase + i * Math.TAU / ringCount;
            Vector3 start = new Vector3(ground.x + Math.cos(angle) * radius, ground.y + 0.14, ground.z + Math.sin(angle) * radius);
            var ringMote = particles.spawn(start)
                    .color(FXColorFunction.constant(i % 2 == 0 ? CLEAVE_PLATINUM : CLEAVE_WHITE))
                    .setScale(i % 2 == 0 ? 0.22F : 0.15F)
                    .setAlpha(0.86F)
                    .alpha((fx, alpha, partial) -> {
                        float t = Mth.clamp((fx.getAge() + partial) / 7.0F, 0.0F, 1.0F);
                        return alpha * (0.45F + 0.55F * t) * (1.0F - t * t * 0.45F);
                    })
                    .setMaxAge(7);
            ringMote.position((fx, pos, motion) -> {
                float t = Mth.clamp(fx.getAge() / 7.0F, 0.0F, 1.0F);
                double r = Mth.lerp(t * t, radius, radius * 0.88);
                double a = angle + 0.18 * t;
                return new Vector3(ground.x + Math.cos(a) * r, ground.y + 0.14 + 0.12 * t, ground.z + Math.sin(a) * r);
            });
        }

        // 11.0-block swirling stellar-gravity inflow streams pulling mobs from the outer pull ring into the center!
        int streamCount = 34;
        for (int i = 0; i < streamCount; i++) {
            double startAngle = (i / (double) streamCount) * Math.TAU + random.nextDouble() * 0.20;
            double startR = Mth.lerp(random.nextDouble(), radius * 0.72, pullRadius);
            double startY = 0.22 + random.nextDouble() * 0.75;
            double swirlDelta = 0.75 + random.nextDouble() * 0.45;
            ColorWrapper tint = switch (i % 3) {
                case 0 -> CLEAVE_GRAVITY;
                case 1 -> CLEAVE_WHITE;
                default -> CLEAVE_PLATINUM;
            };
            Vector3 start = new Vector3(ground.x + Math.cos(startAngle) * startR, ground.y + startY, ground.z + Math.sin(startAngle) * startR);
            var stream = particles.spawn(start)
                    .color(FXColorFunction.constant(tint))
                    .setScale(0.18F + random.nextFloat() * 0.11F)
                    .setAlpha(0.90F)
                    .alpha((fx, alpha, partial) -> {
                        float t = Mth.clamp((fx.getAge() + partial) / 7.0F, 0.0F, 1.0F);
                        return alpha * Mth.sin(t * Mth.PI);
                    })
                    .setMaxAge(7);
            stream.position((fx, pos, motion) -> {
                float t = Mth.clamp(fx.getAge() / 7.0F, 0.0F, 1.0F);
                double pullT = t * t;
                double r = Mth.lerp(pullT, startR, 0.75);
                double a = startAngle + swirlDelta * t;
                double y = Mth.lerp(pullT, startY, 0.28);
                return new Vector3(ground.x + Math.cos(a) * r, ground.y + y, ground.z + Math.sin(a) * r);
            });
        }

        // Expanding platinum star-halo around the elevated White Sword at apex.
        int count = 16;
        for (int i = 0; i < count; i++) {
            double angle = i * Math.TAU / count;
            Vector3 dir = new Vector3(Math.cos(angle), 0.0, Math.sin(angle));
            var mote = spark(top.copy().add(dir.copy().multiply(0.38)), dir.multiply(0.12),
                    i % 2 == 0 ? CLEAVE_PLATINUM : CLEAVE_WHITE,
                    i % 2 == 0 ? 0.22F : 0.15F, 8);
            mote.setAlpha(0.95F);
        }
        for (int i = 0; i < 8; i++) {
            Vector3 scatter = Vector3.random(random).normalize().multiply(0.65 + random.nextDouble() * 0.65);
            spark(top.copy().add(scatter), scatter.multiply(-0.11), CLEAVE_WHITE, 0.15F, 7);
        }
    }

    private static void aerialCleaveImpact(Vec3 impact, float radius, RandomSource random) {
        Vec3 ground = impact.subtract(0.0, 0.25, 0.0);
        double scale = Math.max(1.0, radius / 4.8);
        // Bottled-Stars-style 96-segment volumetric starlight shockwave sweeping across the full 6.0-block cleave radius.
        BottledStarsWave.spawn(ground, radius);

        // Bottled-Stars-style triple layered descending celestial strike shafts scaled to match the wider 6.0 radius.
        Vec3 top = ground.add(0.0, 9.8 * scale, 0.0);
        cleaveDescentBeam(ground.add(-0.62 * scale, 0.0, 0.30 * scale), top.add(-0.40 * scale, 0.0, 0.20 * scale),
                4.6 * scale, 2.9 * scale, CLEAVE_WHITE, 0.72F);
        cleaveDescentBeam(ground.add(0.62 * scale, 0.0, -0.30 * scale), top.add(0.40 * scale, 0.0, -0.20 * scale),
                4.3 * scale, 2.7 * scale, CLEAVE_PLATINUM, 0.78F);
        cleaveDescentBeam(ground, top, 3.8 * scale, 2.5 * scale, ColorWrapper.WHITE, 1.0F);

        // Bright center starlight flash + radial sparkling burst scaled across the 6.0-block blast.
        Vec3 center = ground.add(0.0, 0.35, 0.0);
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        particles.spawn(new Vector3(center.add(0.0, 0.56, 0.0)))
                .setScale((float) (3.3 * scale)).setAlpha(1.0F).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(8);
        double startingAngle = random.nextDouble() * Math.TAU;
        int sparkCount = 68;
        for (int i = 0; i < sparkCount; i++) {
            double angle = startingAngle + (i + random.nextDouble()) * Math.TAU / sparkCount;
            Vec3 direction = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
            Vec3 position = center.add(direction.scale(random.nextDouble() * 1.35 * scale));
            Vec3 motion = direction.scale((0.40 + random.nextDouble() * 0.52) * scale)
                    .add(0.0, 0.05 + random.nextDouble() * 0.22, 0.0);
            particles.spawn(new Vector3(position))
                    .setScale(0.15F + random.nextFloat() * 0.30F).setAlpha(0.92F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? CLEAVE_GRAVITY
                            : (i % 3 == 0 ? CLEAVE_PLATINUM : (i % 2 == 0 ? CLEAVE_WHITE : ColorWrapper.WHITE))))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(motion)).setGravity(Vector3.y(-0.025))
                    .setMaxAge(9 + random.nextInt(8));
        }
        // Lingering platinum starlight rim rising softly along the outer edge of the 6.0-block cleave circle.
        for (int i = 0; i < 18; i++) {
            double angle = startingAngle + i * Math.TAU / 18.0 + random.nextDouble() * 0.15;
            double r = radius * (0.82 + random.nextDouble() * 0.18);
            Vector3 rimPos = new Vector3(ground.x + Math.cos(angle) * r, ground.y + 0.18, ground.z + Math.sin(angle) * r);
            particles.spawn(rimPos)
                    .color(FXColorFunction.constant(i % 2 == 0 ? CLEAVE_PLATINUM : CLEAVE_WHITE))
                    .setScale(0.16F + random.nextFloat() * 0.10F)
                    .setAlpha(0.84F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(0.0, 0.055 + random.nextDouble() * 0.045, 0.0))
                    .setMaxAge(12 + random.nextInt(7));
        }
    }

    private static void cleaveDescentBeam(Vec3 foot, Vec3 top, double footWidth, double topWidth,
                                          ColorWrapper color, float opacity) {
        Vec3 leadingEdge = top.lerp(foot, 0.48);
        var beam = EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM).spawn(new Vector3(leadingEdge))
                .setup(new Vector3(top), footWidth, topWidth);
        beam.position((fx, position, motion) -> {
            float t = Mth.clamp(fx.getAge() / 2.5F, 0.0F, 1.0F);
            return new Vector3(leadingEdge.lerp(foot, t * (2.0F - t)));
        });
        beam.setAlpha(opacity).color(FXColorFunction.constant(color))
                .alpha((fx, alpha, partial) -> {
                    float age = fx.getAge() + partial;
                    float fade = 1.0F - Mth.clamp((age - 2.5F) / 11.5F, 0.0F, 1.0F);
                    return alpha * fade * fade;
                })
                .setMaxAge(14);
    }

    private static void voidRift(Vec3 center, boolean arrive, boolean vanish, RandomSource random) {
        // Spawn the true 3D animated spatial void rift (line -> tearing dark starry void -> closing line).
        BladeRiftEffects.spawn(center, arrive, vanish, random);

        // Subtle accompanying void sparks drawn into or bursting out of the spatial tear.
        Vector3 origin = new Vector3(center);
        int moteCount = vanish ? 12 : (arrive ? 10 : 7);
        for (int i = 0; i < moteCount; i++) {
            Vector3 dir = Vector3.random(random).normalize();
            double dist = 0.25 + random.nextDouble() * (vanish ? 0.90 : 0.65);
            ColorWrapper tint = switch (i % 3) {
                case 0 -> RIFT_CORE;
                case 1 -> RIFT_VOID;
                default -> RIFT_DEEP;
            };
            if (arrive) {
                spark(origin.copy().add(dir.copy().multiply(0.18)),
                        dir.multiply(0.07 + random.nextDouble() * 0.10),
                        tint, 0.10F + random.nextFloat() * 0.07F, 9 + random.nextInt(5));
            } else {
                spark(origin.copy().add(dir.copy().multiply(dist)),
                        dir.multiply(-0.075 - random.nextDouble() * 0.05),
                        tint, 0.095F + random.nextFloat() * 0.06F, 8 + random.nextInt(5));
            }
        }
    }

    private static VFXFacingParticle spark(
            Vector3 position, Vector3 motion, ColorWrapper tint, float scale, int maxAge) {
        var spark = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(position);
        spark.setScale(scale)
                .setAlpha(0.85F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .color(FXColorFunction.constant(tint))
                .setMotion(motion)
                .setMaxAge(maxAge);
        return spark;
    }
}
