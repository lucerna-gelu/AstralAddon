package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.StarblessedAnkhEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodData;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StarblessedAnkhHandler {

    private static final int MIN_BUFF_TICKS = 60;
    private static final int MAX_BUFF_TICKS = 240;
    private static final int INFINITE_BUFF_TICKS = 160;
    private static final int INSTANT_BUFF_TICKS = 160;
    private static final int FX_COOLDOWN_TICKS = 8;

    private static final int SATURATION_INTERVAL_TICKS = 60;
    private static final int SATURATION_DAMAGE_PAUSE_TICKS = 60;
    private static final float SATURATION_STEP = 0.5F;
    private static final float MAX_SATURATION = 20.0F;
    private static final double MIN_BASE_WALK_SPEED = 0.1;
    private static final double SPRINT_SPEED_FACTOR = 1.3;

    private static final ResourceLocation KNOCKBACK_MODIFIER_ID =
            AstralAddon.key("starblessed_ankh_knockback");
    private static final ResourceLocation EXPLOSION_KNOCKBACK_MODIFIER_ID =
            AstralAddon.key("starblessed_ankh_explosion_knockback");
    private static final ResourceLocation WATER_EFFICIENCY_MODIFIER_ID =
            AstralAddon.key("starblessed_ankh_water_efficiency");
    private static final ResourceLocation SPEED_FLOOR_MODIFIER_ID =
            AstralAddon.key("starblessed_ankh_speed_floor");

    private static final List<Holder<MobEffect>> FALLBACK_BUFFS = List.of(
            MobEffects.MOVEMENT_SPEED,
            MobEffects.REGENERATION,
            MobEffects.DAMAGE_RESISTANCE
    );

    private static final Map<UUID, Long> LAST_DAMAGED_TICK = new HashMap<>();
    private static final CooldownTracker FX_COOLDOWN = new CooldownTracker();

    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getResult() == MobEffectEvent.Applicable.Result.DO_NOT_APPLY) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        if (!StarblessedAnkhItem.isActive(player)) return;

        MobEffectInstance incoming = event.getEffectInstance();
        if (incoming.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return;

        event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        transmuteHarmful(player, incoming);
    }

    public static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isAlive()
                && StarblessedAnkhItem.isActive(player)) {
            event.setCanceled(true);
        }
    }

    public static void onDamageTaken(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0F) {
            LAST_DAMAGED_TICK.put(player.getUUID(), player.serverLevel().getGameTime());
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean active = player.isAlive() && StarblessedAnkhItem.isActive(player);
        syncAttributes(player, active);
        if (!active) return;

        purgeHarmfulFallback(player);
        tickSustenance(player);
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_DAMAGED_TICK.remove(id);
        FX_COOLDOWN.remove(id);
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        LAST_DAMAGED_TICK.clear();
        FX_COOLDOWN.clear();
    }

    private static void syncAttributes(ServerPlayer player, boolean active) {
        syncFixedModifier(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_MODIFIER_ID, 1.0, active);
        syncFixedModifier(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, EXPLOSION_KNOCKBACK_MODIFIER_ID, 1.0, active);
        syncFixedModifier(player, Attributes.WATER_MOVEMENT_EFFICIENCY, WATER_EFFICIENCY_MODIFIER_ID, 1.0, active);
        syncSpeedFloor(player, active);
    }

    private static void syncFixedModifier(ServerPlayer player, Holder<Attribute> attribute,
                                          ResourceLocation id, double amount, boolean active) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        boolean has = instance.hasModifier(id);
        if (active && !has) {
            instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        } else if (!active && has) {
            instance.removeModifier(id);
        }
    }

    private static void syncSpeedFloor(ServerPlayer player, boolean active) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        AttributeModifier existing = speed.getModifier(SPEED_FLOOR_MODIFIER_ID);
        if (!active) {
            if (existing != null) {
                speed.removeModifier(SPEED_FLOOR_MODIFIER_ID);
            }
            return;
        }

        double floor = Math.max(MIN_BASE_WALK_SPEED, speed.getBaseValue())
                * (player.isSprinting() ? SPRINT_SPEED_FACTOR : 1.0);
        double withoutOurs = existing == null
                ? speed.getValue()
                : speed.getValue() / Math.max(1.0E-4, 1.0 + existing.amount());

        if (withoutOurs >= floor - 1.0E-4) {
            if (existing != null) {
                speed.removeModifier(SPEED_FLOOR_MODIFIER_ID);
            }
            return;
        }

        if (withoutOurs <= 1.0E-4) {
            // A -100% total multiplier cannot be recovered multiplicatively.
            if (existing != null) {
                speed.removeModifier(SPEED_FLOOR_MODIFIER_ID);
            }
            return;
        }

        double needed = Mth.clamp(floor / withoutOurs - 1.0, 0.0, 20.0);
        if (existing == null || Math.abs(existing.amount() - needed) > 1.0E-3) {
            if (existing != null) {
                speed.removeModifier(SPEED_FLOOR_MODIFIER_ID);
            }
            speed.addTransientModifier(new AttributeModifier(
                    SPEED_FLOOR_MODIFIER_ID, needed, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void purgeHarmfulFallback(ServerPlayer player) {
        List<MobEffectInstance> harmful = null;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                if (harmful == null) {
                    harmful = new ArrayList<>(2);
                }
                harmful.add(effect);
            }
        }
        if (harmful == null) return;
        for (MobEffectInstance effect : harmful) {
            if (player.removeEffect(effect.getEffect())) {
                transmuteHarmful(player, effect);
            }
        }
    }

    private static void tickSustenance(ServerPlayer player) {
        FoodData food = player.getFoodData();
        if (food.getFoodLevel() < 20) {
            food.setFoodLevel(20);
        }
        if (player.tickCount % SATURATION_INTERVAL_TICKS != 0) return;

        float saturation = food.getSaturationLevel();
        if (saturation >= MAX_SATURATION) return;

        long now = player.serverLevel().getGameTime();
        Long lastDamaged = LAST_DAMAGED_TICK.get(player.getUUID());
        if (lastDamaged != null && !CooldownTracker.ready(now, lastDamaged, SATURATION_DAMAGE_PAUSE_TICKS)) {
            return;
        }

        food.setSaturation(Math.min(MAX_SATURATION, saturation + SATURATION_STEP));
    }

    private static void transmuteHarmful(ServerPlayer player, MobEffectInstance harmful) {
        Holder<MobEffect> target = mapToBeneficial(player, harmful.getEffect());
        if (target.value().getCategory() == MobEffectCategory.HARMFUL) return;

        int maxAmp = (target.is(MobEffects.DAMAGE_RESISTANCE) || target.is(MobEffects.ABSORPTION)) ? 0 : 1;
        int amplifier = Mth.clamp(harmful.getAmplifier(), 0, maxAmp);
        int duration;
        if (harmful.getEffect().is(MobEffects.HARM)) {
            duration = INSTANT_BUFF_TICKS;
        } else if (harmful.isInfiniteDuration()) {
            duration = INFINITE_BUFF_TICKS;
        } else {
            duration = Mth.clamp(harmful.getDuration(), MIN_BUFF_TICKS, MAX_BUFF_TICKS);
        }

        MobEffectInstance existing = player.getEffect(target);
        if (existing != null && existing.getAmplifier() >= amplifier
                && (existing.isInfiniteDuration() || existing.getDuration() > (int) (duration * 0.75F))) {
            return;
        }

        // Immunity always holds; spending Glimmer fuels the conversion into a beneficial blessing.
        if (!StellarManaHandler.spend(player, ModConfigAA.starblessedAnkhTransmuteGlimmerCost(),
                StellarManaSpendEffect.Style.PURIFY_BLOOM)) {
            return;
        }

        player.addEffect(new MobEffectInstance(target, duration, amplifier, false, false, true));

        long now = player.serverLevel().getGameTime();
        if (FX_COOLDOWN.tryAcquire(player.getUUID(), now, FX_COOLDOWN_TICKS)) {
            new StarblessedAnkhEffect(player.getId(), 1)
                    .sendToNearby(player.serverLevel(), player.blockPosition());
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9, player.getZ(),
                    SoundsAA.STARBLESSED_ANKH_TRANSMUTE, SoundSource.PLAYERS,
                    0.52F, 0.96F + player.getRandom().nextFloat() * 0.14F);
        }
    }

    private static Holder<MobEffect> mapToBeneficial(ServerPlayer player, Holder<MobEffect> harmful) {
        if (harmful.is(MobEffects.POISON) || harmful.is(MobEffects.WITHER) || harmful.is(MobEffects.HUNGER)) {
            return MobEffects.REGENERATION;
        }
        if (harmful.is(MobEffects.WEAKNESS)) {
            return MobEffects.DAMAGE_BOOST;
        }
        if (harmful.is(MobEffects.MOVEMENT_SLOWDOWN)) {
            return MobEffects.MOVEMENT_SPEED;
        }
        if (harmful.is(MobEffects.DIG_SLOWDOWN)) {
            return MobEffects.DIG_SPEED;
        }
        if (harmful.is(MobEffects.BLINDNESS) || harmful.is(MobEffects.DARKNESS)) {
            return MobEffects.NIGHT_VISION;
        }
        if (harmful.is(MobEffects.LEVITATION)) {
            return MobEffects.SLOW_FALLING;
        }
        if (harmful.is(MobEffects.HARM)) {
            return MobEffects.ABSORPTION;
        }
        if (harmful.is(MobEffects.UNLUCK)) {
            return MobEffects.LUCK;
        }
        if (harmful.is(MobEffects.CONFUSION) || harmful.is(MobEffects.OOZING) || harmful.is(MobEffects.WEAVING)
                || harmful.is(MobEffects.WIND_CHARGED) || harmful.is(MobEffects.INFESTED)
                || harmful.is(MobEffects.BAD_OMEN) || harmful.is(MobEffects.RAID_OMEN)
                || harmful.is(MobEffects.TRIAL_OMEN)) {
            return MobEffects.DAMAGE_RESISTANCE;
        }
        for (Holder<MobEffect> candidate : FALLBACK_BUFFS) {
            if (!player.hasEffect(candidate)) {
                return candidate;
            }
        }
        return MobEffects.MOVEMENT_SPEED;
    }
}
