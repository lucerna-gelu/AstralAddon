package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import com.fly.astraladdon.mixin.BladeLivingEntityAccessor;
import com.fly.astraladdon.mixin.TimeStopControllerAccessor;
import hellfirepvp.astralsorcery.common.util.time.TimeStopController;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import com.fly.astraladdon.common.util.CooldownTracker;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class AstralBladeCombat {

    private static final ResourceLocation WARD = AstralAddon.key("blade_ward");
    private static final int STRIKE_COST = 1;
    private static final int OWNER_ASSIST_TICKS = 60;
    private static final Map<ServerLevel, Map<BurnKey, Starfire>> BURNS = new HashMap<>();
    private static final Map<ServerLevel, Set<UUID>> OCTANS_TARGETS = new HashMap<>();
    private static final Map<UUID, AssistTarget> OWNER_ASSIST = new HashMap<>();
    private static final Map<UUID, Long> HOROLOGIUM_SOUND_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> EVORSIO_SOUND_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> ARMARA_SOUND_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Long> AEVITAS_SOUND_COOLDOWN = new HashMap<>();
    private static final CooldownTracker FORNAX_SOUND_COOLDOWN = new CooldownTracker();

    private AstralBladeCombat() {}

    // BYPASSES_COOLDOWN lets these hits through, but vanilla still replaces both fields on hit.
    // Preserve the existing window for other attackers while keeping normal hurt animation and events.
    static boolean hurtIndependently(LivingEntity victim, DamageSource source, float damage) {
        var cooldown = (BladeLivingEntityAccessor) victim;
        int remaining = victim.invulnerableTime;
        float lastHurt = cooldown.astraladdon$getLastHurt();
        try {
            return victim.hurt(source, damage);
        } finally {
            victim.invulnerableTime = remaining;
            cooldown.astraladdon$setLastHurt(lastHurt);
        }
    }

    static boolean canAffordStrike(ServerPlayer owner) {
        return Sovereign.crowned(owner)
                || (StellarMana.canUseEquipment(owner)
                && StellarManaHandler.availableGlimmer(owner) + 1.0E-6 >= ModConfigAA.astralBladeStrikeGlimmerCost());
    }

    public static boolean hit(AstralBladeEntity blade, ServerPlayer owner, LivingEntity victim) {
        return hit(blade, owner, victim, 1.0F);
    }

    public static boolean hit(AstralBladeEntity blade, ServerPlayer owner, LivingEntity victim, float damageScale) {
        BladeCombatStats stats = blade.stats();
        if (stats.damage() <= 0 || damageScale <= 0) return false;
        var hit = BladePlayerBonuses.rollHit(owner);
        float damage = stats.damage() * hit.criticalMultiplier() * damageScale;
        if (damage <= 0) return false;
        if (!Sovereign.crowned(owner) && !StellarManaHandler.spend(
                owner, ModConfigAA.astralBladeStrikeGlimmerCost(), StellarManaSpendEffect.Style.QUIET_FADE)) return false;
        if (blade.isEcho()) damage *= stats.echoRatio();
        ServerLevel level = owner.serverLevel();
        DamageSource source = blade.isEcho()
                ? DamageTypesAA.source(level, DamageTypesAA.BLADE_ECHO, blade, owner)
                : DamageTypesAA.source(level, DamageTypesAA.BLADE, blade, owner);
        Vec3 impact = victim.getBoundingBox().getCenter();
        float healthBefore = victim.getHealth();
        if (!hurtIndependently(victim, source, damage)) {
            return false;
        }

        float dealt = Math.max(0, healthBefore - victim.getHealth());
        int trailBladeId = blade.isEcho() ? -1 : blade.getId();
        int trailMask = 0;
        if (dealt > 0) {
            if (trailBladeId >= 0 && blade.hasAttunement(BladeAttunement.DISCIDIA)) {
                trailMask |= 1 << BladeAttunement.DISCIDIA.ordinal();
            }
            float previousHealth = owner.getHealth();
            float previousAbsorption = owner.getAbsorptionAmount();
            double leechRatio = stats.leechRatio() + hit.leech();
            if (leechRatio > 0) {
                owner.heal((float) (dealt * leechRatio));
            }
            if (blade.hasAttunement(BladeAttunement.ARMARA)) {
                grantWard(owner, (float) (dealt * stats.wardRatio()), stats.wardCapacity(owner.getMaxHealth()));
            }
            boolean ward = owner.getAbsorptionAmount() > previousAbsorption;
            boolean leech = blade.hasAttunement(BladeAttunement.AEVITAS) && owner.getHealth() > previousHealth;
            blade.flashWardOrLeech(level, ward, leech);
            if (ward) {
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.WARD_GAIN,
                        owner.getBoundingBox().getCenter(), owner.getId(), trailBladeId);
                long now = level.getGameTime();
                Long lastWard = ARMARA_SOUND_COOLDOWN.get(owner.getUUID());
                if (lastWard == null || now - lastWard >= 10) {
                    ARMARA_SOUND_COOLDOWN.put(owner.getUUID(), now);
                    SoundsAA.play(level, owner.getX(), owner.getY() + 0.9, owner.getZ(),
                            SoundsAA.ASTRAL_BLADE_ARMARA, SoundSource.PLAYERS,
                            0.54F, 0.95F + level.random.nextFloat() * 0.12F);
                }
            }
            if (leech) {
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.LEECH_GAIN, impact, owner.getId(), trailBladeId);
                long now = level.getGameTime();
                Long lastLeech = AEVITAS_SOUND_COOLDOWN.get(owner.getUUID());
                if (lastLeech == null || now - lastLeech >= 10) {
                    AEVITAS_SOUND_COOLDOWN.put(owner.getUUID(), now);
                    SoundsAA.play(level, owner.getX(), owner.getY() + 0.9, owner.getZ(),
                            SoundsAA.ASTRAL_BLADE_AEVITAS, SoundSource.PLAYERS,
                            0.52F, 0.95F + level.random.nextFloat() * 0.12F);
                }
            }
        }
        if (victim.isAlive()) {
            if (blade.hasAttunement(BladeAttunement.OCTANS)
                    && victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                            stats.slowTicks(), stats.slowLevel() - 1, false, false, true), owner)) {
                if (trailBladeId >= 0) {
                    trailMask |= 1 << BladeAttunement.OCTANS.ordinal();
                }
                boolean started = OCTANS_TARGETS.computeIfAbsent(level, key -> new HashSet<>()).add(victim.getUUID());
                if (started) {
                    SoundsAA.play(level, impact.x, impact.y, impact.z,
                            SoundsAA.ASTRAL_BLADE_OCTANS, SoundSource.PLAYERS,
                            0.68F, 0.94F + level.random.nextFloat() * 0.14F);
                    if (level.getGameTime() % 5 != 0) {
                        BladeVisualEffect.send(level, BladeVisualEffect.Kind.OCTANS_SLOW, victim);
                    }
                }
            }
            if (blade.hasAttunement(BladeAttunement.FORNAX) && !victim.fireImmune() && !victim.isInWaterOrRain()) {
                if (trailBladeId >= 0) {
                    trailMask |= 1 << BladeAttunement.FORNAX.ordinal();
                }
                callFornaxLight(level, owner, victim, stats);
            }
        }
        if (blade.hasAttunement(BladeAttunement.HOROLOGIUM)) {
            freezeNearby(level, owner, victim.getId(), trailBladeId, impact, stats.freezeRadius());
        }
        if (trailMask != 0) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.TRAIL_PULSE, blade.position(), trailMask, trailBladeId);
        }
        return true;
    }

    private static void freezeNearby(ServerLevel level, ServerPlayer owner, int victimId, int bladeId,
                                     Vec3 impact, float radius) {
        var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(radius),
                target -> target.getBoundingBox().getCenter().distanceToSqr(impact) <= radius * radius
                        && AstralBladeEntity.isHostileTo(owner, target));
        var timeouts = TimeStopControllerAccessor.astraladdon$getFreezeTimeout();
        boolean newlyFrozen = false;
        for (LivingEntity target : targets) {
            if (timeouts.getTimeout(target) <= 0) {
                newlyFrozen = true;
            }
            TimeStopController.freeze(target);
            timeouts.setTimeout(Math.max(BladeCombatStats.HOROLOGIUM_TICKS, timeouts.getTimeout(target)), target);
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.TIME_STOP, target);
        }
        BladeVisualEffect.sendDial(level, victimId, impact, bladeId, radius);
        if (newlyFrozen) {
            long now = level.getGameTime();
            Long last = HOROLOGIUM_SOUND_COOLDOWN.get(owner.getUUID());
            if (last == null || now - last >= 55) {
                HOROLOGIUM_SOUND_COOLDOWN.put(owner.getUUID(), now);
                SoundsAA.play(level, impact.x, impact.y, impact.z,
                        SoundsAA.ASTRAL_BLADE_HOROLOGIUM, SoundSource.PLAYERS, 0.84F, 1.0F);
            }
        }
    }

    public static void pierceArmor(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof AstralBladeEntity blade
                && blade.hasAttunement(BladeAttunement.EVORSIO)) {
            float remaining = (float) blade.stats().armorRemaining();
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (damage, reduction) -> reduction * remaining);
        }
    }

    public static void showArmorPierce(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level() instanceof ServerLevel level
                && event.getSource().getDirectEntity() instanceof AstralBladeEntity blade
                && blade.hasAttunement(BladeAttunement.EVORSIO)
                && event.getReduction(DamageContainer.Reduction.ARMOR) > 0) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.ARMOR_PIERCE,
                    victim.getBoundingBox().getCenter(), victim.getId(), blade.getId());
            long now = level.getGameTime();
            Long last = EVORSIO_SOUND_COOLDOWN.get(victim.getUUID());
            if (last == null || now - last >= 4) {
                if (EVORSIO_SOUND_COOLDOWN.size() > 64) {
                    EVORSIO_SOUND_COOLDOWN.values().removeIf(t -> now - t >= 4);
                }
                EVORSIO_SOUND_COOLDOWN.put(victim.getUUID(), now);
                Vec3 center = victim.getBoundingBox().getCenter();
                SoundsAA.play(level, center.x, center.y, center.z,
                        SoundsAA.ASTRAL_BLADE_EVORSIO, SoundSource.PLAYERS,
                        0.66F, 0.94F + level.random.nextFloat() * 0.14F);
            }
        }
    }

    private static void grantWard(ServerPlayer player, float amount, float capacity) {
        if (player.getAbsorptionAmount() >= capacity) {
            return;
        }
        var attribute = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (attribute != null) {
            updateWardCapacity(player, attribute, capacity);
        }
        player.setAbsorptionAmount(Math.min(capacity, player.getAbsorptionAmount() + amount));
    }

    private static void updateWardCapacity(ServerPlayer player, AttributeInstance attribute, float capacity) {
        var current = attribute.getModifier(WARD);
        if (current == null || current.amount() != capacity) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(WARD, capacity, AttributeModifier.Operation.ADD_VALUE));
            player.setAbsorptionAmount(player.getAbsorptionAmount());
        }
    }

    public static void tickWard(ServerPlayer player) {
        var attribute = player.getAttribute(Attributes.MAX_ABSORPTION);
        if (attribute == null || attribute.getModifier(WARD) == null) {
            return;
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(player.serverLevel().getServer());
        float capacity = bindings.combatStats(player).wardCapacity(player.getMaxHealth());
        if (bindings.isCrowned(player.getUUID())) {
            capacity = Math.max(capacity, bindings.darkTwinStats(player).wardCapacity(player.getMaxHealth()));
        }
        if (player.getAbsorptionAmount() <= 0 || capacity <= 0) {
            attribute.removeModifier(WARD);
            player.setAbsorptionAmount(player.getAbsorptionAmount());
        } else {
            updateWardCapacity(player, attribute, capacity);
        }
    }

    private static void callFornaxLight(ServerLevel level, ServerPlayer owner, LivingEntity victim, BladeCombatStats stats) {
        int interval = stats.burnInterval();
        int duration = stats.burnTicks();
        float damage = stats.burnDamage();
        long now = level.getGameTime();
        var burns = BURNS.computeIfAbsent(level, key -> new HashMap<>());
        var key = new BurnKey(victim.getUUID(), owner.getUUID());
        Starfire existing = burns.get(key);
        if (existing != null && now >= existing.expires()) existing = null;
        boolean newDescent = existing == null || now > existing.impactAt();
        long impactAt = newDescent ? now + BladeCombatStats.FORNAX_DESCENT_TICKS : existing.impactAt();
        long startsAt = existing == null ? impactAt : existing.startsAt();
        // Keep the stronger burn when both twin blades hit the same target (never overwrite 3-layer sky Fornax with 1-layer).
        float bestDamage = existing == null ? damage : Math.max(existing.damage(), damage);
        int bestInterval = existing == null ? interval : Math.min(existing.interval(), interval);
        long bestExpires = existing == null ? impactAt + duration : Math.max(existing.expires(), impactAt + duration);
        int mergedMask = existing == null ? stats.mask() : (existing.attunementMask() | stats.mask());
        long nextDamage = existing == null ? impactAt : Math.min(existing.nextDamage(), now + bestInterval);
        burns.put(key, new Starfire(startsAt, impactAt, bestExpires, nextDamage, bestInterval, bestDamage, mergedMask));
        if (newDescent) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.FORNAX_DESCENT, victim);
        }
    }

    public static void tickCombatEffects(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            tickOctans(level);
            tickStarfire(level);
        }
    }

    private static void tickOctans(ServerLevel level) {
        var targets = OCTANS_TARGETS.get(level);
        if (targets == null || level.getGameTime() % 5 != 0) {
            return;
        }
        targets.removeIf(uuid -> {
            if (!(level.getEntity(uuid) instanceof LivingEntity victim) || !victim.isAlive()) {
                return true;
            }
            MobEffectInstance slow = victim.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (slow == null || slow.isVisible()) {
                return true;
            }
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.OCTANS_SLOW, victim);
            return false;
        });
        if (targets.isEmpty()) {
            OCTANS_TARGETS.remove(level);
        }
    }

    private static void tickStarfire(ServerLevel level) {
        var burns = BURNS.get(level);
        if (burns == null) {
            return;
        }
        long now = level.getGameTime();
        var litVictims = now % BladeCombatStats.STARFIRE_REFRESH_TICKS == 0 ? new HashSet<UUID>() : null;
        Holder<DamageType> starfireHolder = null;
        record PendingBurnHit(LivingEntity victim, DamageSource source, float damage) {}
        List<PendingBurnHit> pendingHits = null;
        var iterator = burns.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BurnKey key = entry.getKey();
            Starfire burn = entry.getValue();
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(key.owner());
            if (now >= burn.expires() || owner == null || !owner.isAlive() || owner.serverLevel() != level
                    || !(level.getEntity(key.victim()) instanceof LivingEntity victim)
                    || !victim.isAlive() || victim.fireImmune() || victim.isInWaterOrRain()) {
                iterator.remove();
                continue;
            }
            if (now < burn.startsAt()) {
                continue;
            }
            if (now == burn.impactAt()) {
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.FORNAX_IMPACT, victim);
                if (FORNAX_SOUND_COOLDOWN.tryAcquire(key.owner(), now, 3)) {
                    Vec3 center = victim.getBoundingBox().getCenter();
                    SoundsAA.play(level, center.x, center.y, center.z,
                            SoundsAA.ASTRAL_BLADE_FORNAX, SoundSource.PLAYERS,
                            0.74F, 0.94F + level.random.nextFloat() * 0.14F);
                }
                if (litVictims != null) {
                    litVictims.add(key.victim());
                }
            } else if (litVictims != null && litVictims.add(key.victim())) {
                BladeVisualEffect.send(level, BladeVisualEffect.Kind.STARFIRE_EMBERS, victim);
            }
            if (now >= burn.nextDamage()) {
                if (starfireHolder == null) {
                    starfireHolder = DamageTypesAA.holder(level, DamageTypesAA.STARFIRE);
                }
                DamageSource damage = new StarfireSource(starfireHolder, owner, burn.attunementMask());
                if (pendingHits == null) pendingHits = new ArrayList<>();
                pendingHits.add(new PendingBurnHit(victim, damage, burn.damage()));
                entry.setValue(burn.afterDamage(now));
            }
        }
        if (burns.isEmpty()) {
            BURNS.remove(level);
        }
        if (pendingHits != null) {
            for (PendingBurnHit hit : pendingHits) {
                if (hit.victim().isAlive()) {
                    hurtIndependently(hit.victim(), hit.source(), hit.damage());
                }
            }
        }
    }

    public static void recordOwnerAssist(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer owner)) return;
        LivingEntity victim = event.getEntity();
        if (victim == owner || victim instanceof Player || !victim.isAlive()) return;
        // Ignore hits dealt by the blade itself or automatic defensive stars so Assist only tracks the owner's own attacks.
        if (source.is(DamageTypesAA.BLADE) || source.is(DamageTypesAA.BLADE_ECHO)
                || source.is(DamageTypesAA.STARFIRE) || source.is(DamageTypesAA.BOTTLED_STAR)) {
            return;
        }
        OWNER_ASSIST.put(owner.getUUID(), new AssistTarget(victim.getUUID(), owner.serverLevel().getGameTime() + OWNER_ASSIST_TICKS));
    }

    @Nullable
    public static LivingEntity ownerAssistTarget(ServerPlayer owner) {
        AssistTarget mark = OWNER_ASSIST.get(owner.getUUID());
        if (mark == null) return null;
        if (owner.serverLevel().getGameTime() > mark.expiresAt()) {
            OWNER_ASSIST.remove(owner.getUUID());
            return null;
        }
        if (owner.serverLevel().getEntity(mark.targetId()) instanceof LivingEntity target && target.isAlive()) {
            return target;
        }
        OWNER_ASSIST.remove(owner.getUUID());
        return null;
    }

    public static void clearOwnerEffects(ServerPlayer player) {
        var owner = player.getUUID();
        OWNER_ASSIST.remove(owner);
        HOROLOGIUM_SOUND_COOLDOWN.remove(owner);
        ARMARA_SOUND_COOLDOWN.remove(owner);
        AEVITAS_SOUND_COOLDOWN.remove(owner);
        BURNS.values().removeIf(burns -> {
            burns.keySet().removeIf(key -> key.owner().equals(owner));
            return burns.isEmpty();
        });
        tickWard(player);
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OWNER_ASSIST.remove(player.getUUID());
            HOROLOGIUM_SOUND_COOLDOWN.remove(player.getUUID());
            ARMARA_SOUND_COOLDOWN.remove(player.getUUID());
            AEVITAS_SOUND_COOLDOWN.remove(player.getUUID());
            FORNAX_SOUND_COOLDOWN.remove(player.getUUID());
            AstralBladeHandler.removeCooldown(player.getUUID());
            StarlightArrowProjectile.removeCooldown(player.getUUID());
            AstralBladeBindings.get(player.serverLevel().getServer()).evictCombatCache(player.getUUID());
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        BURNS.clear();
        OCTANS_TARGETS.clear();
        OWNER_ASSIST.clear();
        HOROLOGIUM_SOUND_COOLDOWN.clear();
        EVORSIO_SOUND_COOLDOWN.clear();
        ARMARA_SOUND_COOLDOWN.clear();
        AEVITAS_SOUND_COOLDOWN.clear();
        FORNAX_SOUND_COOLDOWN.clear();
        AstralBladeHandler.clearCooldowns();
        AstralBladeEntity.clearSoundCooldowns();
        StarlightArrowProjectile.clearCooldowns();
        BottledStarProjectile.clearCooldowns();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            BURNS.remove(level);
            OCTANS_TARGETS.remove(level);
            if (level == level.getServer().overworld()) {
                HOROLOGIUM_SOUND_COOLDOWN.clear();
                EVORSIO_SOUND_COOLDOWN.clear();
                ARMARA_SOUND_COOLDOWN.clear();
                AEVITAS_SOUND_COOLDOWN.clear();
                FORNAX_SOUND_COOLDOWN.clear();
            }
        }
    }

    public static int deathConstellationColor(DamageSource source) {
        int mask;
        if (source.getDirectEntity() instanceof AstralBladeEntity blade) {
            mask = blade.stats().mask();
        } else if (source instanceof StarfireSource starfire) {
            mask = starfire.attunementMask;
        } else {
            return 0xFFFFFF;
        }
        if (mask == 0) return 0xFFFFFF;

        var active = Arrays.stream(BladeAttunement.values())
                .filter(star -> (mask & (1 << star.ordinal())) != 0)
                .toList();
        var star = active.get(ThreadLocalRandom.current().nextInt(active.size()));
        return star.constellation().getConstellationColor().getColor() & 0xFFFFFF;
    }

    public static void dropTreasure(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof ServerPlayer owner)
                || !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT)) {
            return;
        }
        DamageSource damage = event.getSource();
        BladeCombatStats stats;
        if (damage.getDirectEntity() instanceof AstralBladeEntity blade) {
            stats = blade.stats();
        } else if (damage instanceof StarfireSource) {
            var bindings = AstralBladeBindings.get(level.getServer());
            stats = bindings.combatStats(owner);
            if (bindings.isCrowned(owner.getUUID())) {
                var darkStats = bindings.darkTwinStats(owner);
                if (darkStats.caches() > stats.caches()) {
                    stats = darkStats;
                }
            }
        } else {
            return;
        }
        if (stats.count(BladeAttunement.MINERALIS) > 0) {
            AstralBladeTreasure.drop(level, victim, stats);
        }
    }

    private record AssistTarget(UUID targetId, long expiresAt) {}

    private record BurnKey(UUID victim, UUID owner) {}

    private record Starfire(long startsAt, long impactAt, long expires, long nextDamage, int interval, float damage,
                            int attunementMask) {
        private Starfire afterDamage(long now) {
            return new Starfire(startsAt, impactAt, expires, now + interval, interval, damage, attunementMask);
        }
    }

    private static final class StarfireSource extends DamageSource {
        private final int attunementMask;

        private StarfireSource(Holder<DamageType> type, ServerPlayer owner, int attunementMask) {
            super(type, null, owner);
            this.attunementMask = attunementMask;
        }
    }
}
