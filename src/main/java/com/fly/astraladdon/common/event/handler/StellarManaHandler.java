package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.perk.StellarManaPerks;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class StellarManaHandler {
    private static final int RECOVERY_INTERVAL = 5;
    private static final int QUIET_FADE_COOLDOWN_TICKS = 8;
    private static final double GLIMMER_NIGHT_RECOVERY = 0.75;
    private static final double GLIMMER_BASE_RECOVERY = 0.25;
    private static final double STAR_NIGHT_RECOVERY = GLIMMER_NIGHT_RECOVERY / StellarMana.MANA_PER_STAR;
    private static final double STAR_BASE_RECOVERY = GLIMMER_BASE_RECOVERY / StellarMana.MANA_PER_STAR;
    private static final Map<UUID, Long> QUIET_FADE_COOLDOWN = new HashMap<>();

    private StellarManaHandler() {}

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()
                || player.tickCount % RECOVERY_INTERVAL != 0 || !StellarMana.isUnlocked(player)) return;
        var state = currentState(player);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        boolean channelingWeapon = (player.isUsingItem() && player.getUseItem().is(ItemsAA.RADIANCE_PRISM))
                || RainySeasonCombat.isRaining(player);
        boolean recoverGlimmer = !channelingWeapon && state.mana() < state.capacity() && now >= state.recoverAfter();
        boolean recoverStars = state.stars() < state.starCapacity() && now >= state.starsRecoverAfter();
        if (!recoverGlimmer && !recoverStars) return;
        boolean underStars = level.dimensionType().hasSkyLight() && level.isNight()
                && level.canSeeSky(BlockPos.containing(player.getEyePosition())) && !level.isRainingAt(player.blockPosition());
        var updated = state;
        if (recoverGlimmer) {
            updated = updated.withManaInCurrentOrder(updated.mana() + (underStars ? GLIMMER_NIGHT_RECOVERY : GLIMMER_BASE_RECOVERY));
        }
        if (recoverStars) {
            updated = updated.withStarsInCurrentOrder(updated.stars() + (underStars ? STAR_NIGHT_RECOVERY : STAR_BASE_RECOVERY));
            if (Mth.floor(updated.stars()) > Mth.floor(state.stars())) {
                SoundsAA.playPersonal(player, SoundsAA.STELLAR_MANA_STAR_RESTORE, SoundSource.PLAYERS, 0.45F, 1.0F);
                new StellarManaSpendEffect(StellarManaSpendEffect.Style.STAR_REKINDLE,
                        state.stars(), updated.stars(), updated.starCapacity(), updated.skyOrderSeed()).sendEffect(player);
            }
        }
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
    }

    public static StellarMana currentState(ServerPlayer player) {
        var state = player.getData(AttachmentsAA.STELLAR_MANA);
        if (state.capacityOverridden()) return state;
        int starCapacity = StellarManaPerks.starCapacity(player);
        int capacity = starCapacity * StellarMana.MANA_PER_STAR;
        if (capacity == state.capacity() && starCapacity == state.starCapacity()) return state;
        var updated = state.withCapacities(capacity, starCapacity, false);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        return updated;
    }

    public static double availableGlimmer(Player player) {
        return CreativeEquipmentRules.bypassesCosts(player) ? Double.POSITIVE_INFINITY : equipmentBalance(player).mana();
    }

    public static boolean hasStars(Player player, int amount) {
        return CreativeEquipmentRules.bypassesCosts(player) || equipmentBalance(player).stars() >= amount;
    }

    private static StellarMana equipmentBalance(Player player) {
        return player instanceof ServerPlayer serverPlayer ? currentState(serverPlayer)
                : player.getExistingData(AttachmentsAA.STELLAR_MANA).orElse(StellarMana.INITIAL);
    }

    public static boolean spend(ServerPlayer player, int amount, StellarManaSpendEffect.Style style) {
        return spend(player, (double) amount, style);
    }

    public static boolean spend(ServerPlayer player, double amount, StellarManaSpendEffect.Style style) {
        if (!(amount > 0)) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        var state = currentState(player);
        if (state.mana() + 1.0E-6 < amount) return false;
        applySpend(player, state, amount, true, style);
        return true;
    }

    public static boolean spendStars(ServerPlayer player, int amount, StellarManaSpendEffect.Style style) {
        if (amount <= 0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        var state = currentState(player);
        if (state.stars() < amount) return false;
        applyStarSpend(player, state, amount, true, style);
        return true;
    }

    public static boolean spendForShieldCharge(ServerPlayer player, float amount) {
        if (amount <= 0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        var state = currentState(player);
        if (state.mana() < amount) return false;
        // Passive charging uses the current recovery timer, so it cannot keep pushing recovery back.
        applySpend(player, state, amount, false, StellarManaSpendEffect.Style.QUIET_FADE);
        return true;
    }

    public static boolean spendForShellUpkeep(ServerPlayer player, double amount) {
        if (amount <= 0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        var state = currentState(player);
        if (state.mana() + 1.0E-6 < amount) return false;
        applySpend(player, state, Math.min(state.mana(), amount), false, StellarManaSpendEffect.Style.QUIET_FADE);
        return true;
    }

    public static boolean spendForShellGuard(ServerPlayer player, double amount) {
        if (amount <= 0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        var state = currentState(player);
        if (state.mana() + 1.0E-6 < amount) return false;
        var style = amount >= 0.95 ? StellarManaSpendEffect.Style.STREAM_SIPHON : StellarManaSpendEffect.Style.QUIET_FADE;
        applySpend(player, state, Math.min(state.mana(), amount), false, style);
        return true;
    }

    public static double spendUpTo(ServerPlayer player, double limit, StellarManaSpendEffect.Style style) {
        if (limit <= 0) return 0;
        if (CreativeEquipmentRules.bypassesCosts(player)) return limit;
        if (!StellarMana.isUnlocked(player)) return 0;
        var state = currentState(player);
        double amount = Math.min(state.mana(), limit);
        if (amount > 0) applySpend(player, state, amount, true, style);
        return amount;
    }

    public static double restoreGlimmer(ServerPlayer player, double amount) {
        if (!(amount > 0) || !StellarMana.isUnlocked(player)) return 0;
        var state = currentState(player);
        if (state.mana() + 1.0E-6 >= state.capacity()) return 0;
        double next = Math.min(state.capacity(), state.mana() + amount);
        double gained = next - state.mana();
        if (gained <= 1.0E-6) return 0;
        var updated = state.withManaInCurrentOrder(next);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        new StellarManaSpendEffect(StellarManaSpendEffect.Style.GLIMMER_RETURN,
                state.mana(), next, updated.capacity(), updated.glimmerOrderSeed()).sendEffect(player);
        return gained;
    }

    public static double restoreStars(ServerPlayer player, double amount) {
        if (!(amount > 0) || !StellarMana.isUnlocked(player)) return 0;
        var state = currentState(player);
        if (state.stars() + 1.0E-6 >= state.starCapacity()) return 0;
        double next = Math.min(state.starCapacity(), state.stars() + amount);
        double gained = next - state.stars();
        if (gained <= 1.0E-6) return 0;
        var updated = state.withStarsInCurrentOrder(next);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        if (Mth.floor(next) > Mth.floor(state.stars())) {
            SoundsAA.playPersonal(player, SoundsAA.STELLAR_MANA_STAR_RESTORE, SoundSource.PLAYERS, 0.45F, 1.0F);
        }
        new StellarManaSpendEffect(StellarManaSpendEffect.Style.STAR_REKINDLE,
                state.stars(), next, updated.starCapacity(), updated.skyOrderSeed()).sendEffect(player);
        return gained;
    }

    private static void applySpend(ServerPlayer player, StellarMana state, double amount,
                                   boolean delayRecovery, StellarManaSpendEffect.Style style) {
        double remaining = state.mana() - amount;
        var spent = state.withMana(remaining, player.getRandom());
        if (delayRecovery) spent = spent.delayRecovery(player.level().getGameTime());
        player.setData(AttachmentsAA.STELLAR_MANA, spent);
        if (style != null && canSendSpendStyle(player, style)) {
            new StellarManaSpendEffect(style, state.mana(), spent.mana(), spent.capacity(), spent.glimmerOrderSeed())
                    .sendEffect(player);
        }
    }

    private static boolean canSendSpendStyle(ServerPlayer player, StellarManaSpendEffect.Style style) {
        if (style != StellarManaSpendEffect.Style.QUIET_FADE) return true;
        long now = player.serverLevel().getGameTime();
        Long last = QUIET_FADE_COOLDOWN.get(player.getUUID());
        if (last != null && now >= last && now - last < QUIET_FADE_COOLDOWN_TICKS) return false;
        if (QUIET_FADE_COOLDOWN.size() > 64) {
            QUIET_FADE_COOLDOWN.values().removeIf(t -> now - t >= QUIET_FADE_COOLDOWN_TICKS);
        }
        QUIET_FADE_COOLDOWN.put(player.getUUID(), now);
        return true;
    }

    private static void applyStarSpend(ServerPlayer player, StellarMana state, double amount,
                                       boolean delayRecovery, StellarManaSpendEffect.Style style) {
        double remaining = state.stars() - amount;
        var spent = state.withStars(remaining, player.getRandom());
        if (delayRecovery) spent = spent.delayStarsRecovery(player.level().getGameTime());
        player.setData(AttachmentsAA.STELLAR_MANA, spent);
        if (style != null && style != StellarManaSpendEffect.Style.QUIET_FADE) {
            new StellarManaSpendEffect(style, state.stars(), spent.stars(), spent.starCapacity(), spent.skyOrderSeed())
                    .sendEffect(player);
        }
    }

    public static void onDamageTaken(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            delayRecovery(player);
        }
    }

    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0 && event.getSource().getEntity() instanceof ServerPlayer player) {
            delayRecovery(player);
        }
    }

    private static void delayRecovery(ServerPlayer player) {
        if (!StellarMana.isUnlocked(player)) return;
        long now = player.level().getGameTime();
        long target = now + StellarMana.RECOVERY_DELAY;
        var raw = player.getData(AttachmentsAA.STELLAR_MANA);
        if (raw.recoverAfter() >= target && raw.starsRecoverAfter() >= target) return;
        var state = currentState(player);
        var updated = state;
        if (updated.mana() < updated.capacity()) {
            updated = updated.delayRecovery(now);
        }
        if (updated.stars() < updated.starCapacity()) {
            updated = updated.delayStarsRecovery(now);
        }
        if (updated != state) {
            player.setData(AttachmentsAA.STELLAR_MANA, updated);
        }
    }
}
