package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.perk.StellarManaPerks;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public class StellarManaHandler {

    private static final int RECOVERY_INTERVAL = 5;
    private static final int QUIET_FADE_COOLDOWN_TICKS = 8;
    private static final int GLIMMER_FULL_COOLDOWN_TICKS = 60;
    private static final CooldownTracker QUIET_FADE_COOLDOWN = new CooldownTracker();
    private static final Set<UUID> GLIMMER_ARMED_FOR_FULL = new HashSet<>();
    private static final CooldownTracker GLIMMER_FULL_COOLDOWN = new CooldownTracker();
    private static final List<Predicate<ServerPlayer>> CHANNELING_CHECKS = new CopyOnWriteArrayList<>();

    static {
        registerChannelingCheck(player -> player.isUsingItem() && player.getUseItem().is(ItemsAA.RADIANCE_PRISM));
        registerChannelingCheck(RainySeasonCombat::isRaining);
    }

    public static void registerChannelingCheck(Predicate<ServerPlayer> predicate) {
        if (predicate != null) {
            CHANNELING_CHECKS.add(predicate);
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()
                || player.tickCount % RECOVERY_INTERVAL != 0 || !StellarMana.isUnlocked(player)) {
            return;
        }
        StellarMana state = currentState(player);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        boolean channelingWeapon = isChanneling(player);
        boolean recoverGlimmer = !channelingWeapon && state.mana() < state.capacity() && now >= state.recoverAfter();
        boolean recoverStars = state.stars() < state.starCapacity() && now >= state.starsRecoverAfter();
        if (!recoverGlimmer && !recoverStars) return;
        boolean underStars = level.dimensionType().hasSkyLight() && level.isNight()
                && level.canSeeSky(BlockPos.containing(player.getEyePosition())) && !level.isRainingAt(player.blockPosition());
        StellarMana updated = state;
        double baseRecovery = ModConfigAA.glimmerBaseRecoveryPerPulse();
        double nightRecovery = ModConfigAA.glimmerNightRecoveryPerPulse();
        double glimmerGain = underStars ? nightRecovery : baseRecovery;
        if (recoverGlimmer) {
            updated = updated.withManaInCurrentOrder(updated.mana() + glimmerGain);
            tryNotifyGlimmerFull(player, state.mana(), updated.mana(), updated.capacity());
        }
        if (recoverStars) {
            updated = updated.withStarsInCurrentOrder(updated.stars() + glimmerGain / StellarMana.MANA_PER_STAR);
            if (Mth.floor(updated.stars()) > Mth.floor(state.stars())) {
                SoundsAA.playPersonal(player, SoundsAA.STELLAR_MANA_STAR_RESTORE, SoundSource.PLAYERS, 0.45F, 1.0F);
                new StellarManaSpendEffect(StellarManaSpendEffect.Style.STAR_REKINDLE,
                        state.stars(), updated.stars(), updated.starCapacity(), updated.skyOrderSeed()).sendEffect(player);
            }
        }
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
    }

    public static StellarMana currentState(ServerPlayer player) {
        StellarMana state = player.getData(AttachmentsAA.STELLAR_MANA);
        if (state.capacityOverridden()) return state;
        int starCapacity = StellarManaPerks.starCapacity(player);
        int capacity = starCapacity * StellarMana.MANA_PER_STAR;
        if (capacity == state.capacity() && starCapacity == state.starCapacity()) return state;
        StellarMana updated = state.withCapacities(capacity, starCapacity, false);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        return updated;
    }

    public static double availableGlimmer(Player player) {
        return CreativeEquipmentRules.bypassesCosts(player) ? Double.POSITIVE_INFINITY : equipmentBalance(player).mana();
    }

    public static boolean hasStars(Player player, int amount) {
        return amount <= 0 || CreativeEquipmentRules.bypassesCosts(player) || equipmentBalance(player).stars() >= amount;
    }

    public static boolean spend(ServerPlayer player, int amount, @Nullable StellarManaSpendEffect.Style style) {
        return spend(player, (double) amount, true, style);
    }

    public static boolean spend(ServerPlayer player, double amount, @Nullable StellarManaSpendEffect.Style style) {
        return spend(player, amount, true, style);
    }

    public static boolean spend(ServerPlayer player, double amount, boolean delayRecovery,
                                @Nullable StellarManaSpendEffect.Style style) {
        if (!Double.isFinite(amount) || amount < 0.0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        if (amount == 0.0) return true;
        StellarMana state = currentState(player);
        if (state.mana() + 1.0E-6 < amount) return false;
        applySpend(player, state, Math.min(state.mana(), amount), delayRecovery, style);
        return true;
    }

    public static boolean spendStars(ServerPlayer player, int amount, @Nullable StellarManaSpendEffect.Style style) {
        if (amount < 0) return false;
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!StellarMana.isUnlocked(player)) return false;
        if (amount == 0) return true;
        StellarMana state = currentState(player);
        if (state.stars() < amount) return false;
        applyStarSpend(player, state, amount, true, style);
        return true;
    }

    public static boolean spendForShieldCharge(ServerPlayer player, float amount) {
        // Passive charging leaves the recovery timer untouched so it cannot stall regeneration.
        return spend(player, amount, false, StellarManaSpendEffect.Style.QUIET_FADE);
    }

    public static boolean spendForShellUpkeep(ServerPlayer player, double amount) {
        return spend(player, amount, false, StellarManaSpendEffect.Style.QUIET_FADE);
    }

    public static boolean spendForShellGuard(ServerPlayer player, double amount) {
        StellarManaSpendEffect.Style style = amount >= 0.95
                ? StellarManaSpendEffect.Style.STREAM_SIPHON
                : StellarManaSpendEffect.Style.QUIET_FADE;
        return spend(player, amount, false, style);
    }

    public static double spendUpTo(ServerPlayer player, double limit, @Nullable StellarManaSpendEffect.Style style) {
        if (limit <= 0.0) return 0.0;
        if (CreativeEquipmentRules.bypassesCosts(player)) return limit;
        if (!StellarMana.isUnlocked(player)) return 0.0;
        StellarMana state = currentState(player);
        double amount = Math.min(state.mana(), limit);
        if (amount > 0.0) {
            applySpend(player, state, amount, true, style);
        }
        return amount;
    }

    public static double restoreGlimmer(ServerPlayer player, double amount) {
        if (!(amount > 0.0) || !StellarMana.isUnlocked(player)) return 0.0;
        StellarMana state = currentState(player);
        if (state.mana() + 1.0E-6 >= state.capacity()) return 0.0;
        double next = Math.min(state.capacity(), state.mana() + amount);
        double gained = next - state.mana();
        if (gained <= 1.0E-6) return 0.0;
        StellarMana updated = state.withManaInCurrentOrder(next);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        tryNotifyGlimmerFull(player, state.mana(), next, updated.capacity());
        new StellarManaSpendEffect(StellarManaSpendEffect.Style.GLIMMER_RETURN,
                state.mana(), next, updated.capacity(), updated.glimmerOrderSeed()).sendEffect(player);
        return gained;
    }

    public static double restoreStars(ServerPlayer player, double amount) {
        if (!(amount > 0.0) || !StellarMana.isUnlocked(player)) return 0.0;
        StellarMana state = currentState(player);
        if (state.stars() + 1.0E-6 >= state.starCapacity()) return 0.0;
        double next = Math.min(state.starCapacity(), state.stars() + amount);
        double gained = next - state.stars();
        if (gained <= 1.0E-6) return 0.0;
        StellarMana updated = state.withStarsInCurrentOrder(next);
        player.setData(AttachmentsAA.STELLAR_MANA, updated);
        if (Mth.floor(next) > Mth.floor(state.stars())) {
            SoundsAA.playPersonal(player, SoundsAA.STELLAR_MANA_STAR_RESTORE, SoundSource.PLAYERS, 0.45F, 1.0F);
        }
        new StellarManaSpendEffect(StellarManaSpendEffect.Style.STAR_REKINDLE,
                state.stars(), next, updated.starCapacity(), updated.skyOrderSeed()).sendEffect(player);
        return gained;
    }

    public static void onDamageTaken(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0F
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            delayRecovery(player);
        }
    }

    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0F && event.getSource().getEntity() instanceof ServerPlayer player) {
            delayRecovery(player);
        }
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        QUIET_FADE_COOLDOWN.remove(id);
        GLIMMER_ARMED_FOR_FULL.remove(id);
        GLIMMER_FULL_COOLDOWN.remove(id);
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        QUIET_FADE_COOLDOWN.clear();
        GLIMMER_ARMED_FOR_FULL.clear();
        GLIMMER_FULL_COOLDOWN.clear();
    }

    private static boolean isChanneling(ServerPlayer player) {
        for (Predicate<ServerPlayer> check : CHANNELING_CHECKS) {
            if (check.test(player)) return true;
        }
        return false;
    }

    private static StellarMana equipmentBalance(Player player) {
        return player instanceof ServerPlayer serverPlayer
                ? currentState(serverPlayer)
                : player.getExistingData(AttachmentsAA.STELLAR_MANA).orElse(StellarMana.INITIAL);
    }

    private static void applySpend(ServerPlayer player, StellarMana state, double amount,
                                   boolean delayRecovery, @Nullable StellarManaSpendEffect.Style style) {
        double remaining = state.mana() - amount;
        StellarMana spent = state.withMana(remaining, player.getRandom());
        if (delayRecovery) {
            spent = spent.delayRecovery(player.level().getGameTime());
        }
        player.setData(AttachmentsAA.STELLAR_MANA, spent);
        double armThreshold = spent.capacity() - Math.max(12.0, spent.capacity() * 0.15);
        if (spent.mana() <= armThreshold) {
            GLIMMER_ARMED_FOR_FULL.add(player.getUUID());
        }
        if (style != null && canSendSpendStyle(player, style)) {
            new StellarManaSpendEffect(style, state.mana(), spent.mana(), spent.capacity(), spent.glimmerOrderSeed())
                    .sendEffect(player);
        }
    }

    private static boolean canSendSpendStyle(ServerPlayer player, StellarManaSpendEffect.Style style) {
        if (style != StellarManaSpendEffect.Style.QUIET_FADE) return true;
        return QUIET_FADE_COOLDOWN.tryAcquire(player.getUUID(), player.serverLevel().getGameTime(), QUIET_FADE_COOLDOWN_TICKS);
    }

    private static void applyStarSpend(ServerPlayer player, StellarMana state, double amount,
                                       boolean delayRecovery, @Nullable StellarManaSpendEffect.Style style) {
        double remaining = state.stars() - amount;
        StellarMana spent = state.withStars(remaining, player.getRandom());
        if (delayRecovery) {
            spent = spent.delayStarsRecovery(player.level().getGameTime());
        }
        player.setData(AttachmentsAA.STELLAR_MANA, spent);
        if (style != null && style != StellarManaSpendEffect.Style.QUIET_FADE) {
            new StellarManaSpendEffect(style, state.stars(), spent.stars(), spent.starCapacity(), spent.skyOrderSeed())
                    .sendEffect(player);
        }
    }

    private static void delayRecovery(ServerPlayer player) {
        if (!StellarMana.isUnlocked(player)) return;
        long now = player.level().getGameTime();
        long target = now + ModConfigAA.manaRecoveryDelayTicks();
        StellarMana raw = player.getData(AttachmentsAA.STELLAR_MANA);
        if (raw.recoverAfter() >= target && raw.starsRecoverAfter() >= target) return;
        StellarMana state = currentState(player);
        StellarMana updated = state;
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

    private static void tryNotifyGlimmerFull(ServerPlayer player, double before, double after, int capacity) {
        if (before + 1.0E-6 >= capacity || after + 1.0E-6 < capacity) return;
        UUID id = player.getUUID();
        if (!GLIMMER_ARMED_FOR_FULL.remove(id)) return;
        if (!GLIMMER_FULL_COOLDOWN.tryAcquire(id, player.serverLevel().getGameTime(), GLIMMER_FULL_COOLDOWN_TICKS)) {
            return;
        }
        SoundsAA.playPersonal(player, SoundsAA.STELLAR_MANA_GLIMMER_FULL, SoundSource.PLAYERS, 0.35F, 1.0F);
    }
}
