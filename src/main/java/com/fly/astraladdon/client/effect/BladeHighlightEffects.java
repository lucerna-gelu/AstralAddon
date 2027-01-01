package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.util.ColorExtractUtil;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BladeHighlightEffects {

    private static final Map<Integer, Long> NEXT_LUCERNA_MOTE = new HashMap<>();
    private static final Map<Integer, BladeStarEffect> TARGET_STARS = new HashMap<>();
    private static final Map<Integer, Long> TREASURE_EXPIRY = new HashMap<>();

    private static ClientLevel level;
    private static long lucernaExpiry;

    public static void setLucernaTargets(ClientLevel current, List<Integer> ids) {
        useLevel(current);
        long now = current.getGameTime();
        lucernaExpiry = now + 14;
        NEXT_LUCERNA_MOTE.keySet().retainAll(Set.copyOf(ids));
        for (int id : ids) {
            NEXT_LUCERNA_MOTE.putIfAbsent(id, now);
        }
    }

    public static void markTarget(ClientLevel current, int id, Vec3 origin, boolean lucerna) {
        useLevel(current);
        BladeStarEffect star = TARGET_STARS.get(id);
        if (star == null || star.isRemoved() || star.isRemovalRequested()) {
            TARGET_STARS.put(id, BladeStarEffect.spawnTarget(current, id, origin, lucerna));
        } else {
            star.refreshLock(lucerna);
        }
    }

    public static void tick(ClientLevel current) {
        useLevel(current);
        if (current == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        long now = current.getGameTime();
        RandomSource random = current.getRandom();
        TARGET_STARS.values().removeIf(BladeStarEffect::isRemoved);
        if (now >= lucernaExpiry) {
            NEXT_LUCERNA_MOTE.clear();
        }
        for (Map.Entry<Integer, Long> entry : NEXT_LUCERNA_MOTE.entrySet()) {
            if (now >= entry.getValue() && current.getEntity(entry.getKey()) instanceof LivingEntity living && living.isAlive()) {
                spawnLucernaMote(current, living, random);
                entry.setValue(now + 9 + random.nextInt(6));
            }
        }
        TREASURE_EXPIRY.values().removeIf(expiry -> now >= expiry);
        if (now % 5 == 0) {
            for (int id : TREASURE_EXPIRY.keySet()) {
                if (current.getEntity(id) instanceof ItemEntity item && item.isAlive()) {
                    spawnTreasureMote(item, random);
                }
            }
        }
    }

    public static void clear() {
        useLevel(null);
    }

    static void markTreasure(ClientLevel current, int id, Vec3 origin) {
        useLevel(current);
        TREASURE_EXPIRY.put(id, current.getGameTime() + 160);
        BladeStarEffect.spawnTreasure(current, id, origin);
    }

    private static void spawnLucernaMote(ClientLevel current, LivingEntity target, RandomSource random) {
        AABB bounds = target.getBoundingBox();
        Vec3 offset = new Vec3((random.nextDouble() - 0.5) * (bounds.getXsize() + 0.50),
                (random.nextDouble() - 0.5) * bounds.getYsize() * 0.72,
                (random.nextDouble() - 0.5) * (bounds.getZsize() + 0.50));
        VFXFacingParticle mote = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH)
                .spawn(new Vector3(bounds.getCenter().add(offset)))
                .color(FXColorFunction.constant(BladeEffects.color(BladeAttunement.LUCERNA)))
                .setAlpha(0.9F)
                .setScale(0.29F + random.nextFloat() * 0.08F)
                .alpha(FXAlphaFunction.FADE_OUT);
        mote.setMaxAge(16 + random.nextInt(7));
        mote.position((fx, position, motion) -> {
            if (level != current || !target.isAlive() || !NEXT_LUCERNA_MOTE.containsKey(target.getId())) {
                fx.requestRemoval();
                return position;
            }
            return new Vector3(target.getBoundingBox().getCenter().add(offset)).addY(fx.getAge() * 0.013);
        });
    }

    private static void spawnTreasureMote(ItemEntity item, RandomSource random) {
        ColorWrapper color = ColorExtractUtil.getColor(item.getItem())
                .orElseGet(() -> BladeEffects.color(BladeAttunement.MINERALIS));
        Vector3 position = new Vector3(item.getBoundingBox().getCenter()).add(
                (random.nextDouble() - 0.5) * 0.42, random.nextDouble() * 0.17,
                (random.nextDouble() - 0.5) * 0.42);
        Vector3 rise = Vector3.y(0.0007 + random.nextDouble() * 0.0004);
        float size = 0.20F + random.nextFloat() * 0.13F;
        int lifetime = 22 + random.nextInt(10);
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);
        VFXFacingParticle halo = particles.spawn(position)
                .color(FXColorFunction.constant(color))
                .setScale(size)
                .alpha(FXAlphaFunction.FADE_OUT);
        halo.setGravity(rise).setMaxAge(lifetime);
        VFXFacingParticle core = particles.spawn(position.copy())
                .color(FXColorFunction.WHITE)
                .setScale(size * 0.3F)
                .alpha(FXAlphaFunction.FADE_OUT);
        core.setGravity(rise).setMaxAge(lifetime);
    }

    private static void useLevel(ClientLevel current) {
        if (level != current) {
            level = current;
            NEXT_LUCERNA_MOTE.clear();
            TARGET_STARS.values().forEach(BladeStarEffect::requestRemoval);
            TARGET_STARS.clear();
            TREASURE_EXPIRY.clear();
        }
    }
}
