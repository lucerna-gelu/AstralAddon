package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.libra.LibraDebt;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.util.CooldownTracker;
import com.fly.astraladdon.common.visual.LibraEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import com.fly.astraladdon.mixin.AccessorLivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class LibraCombat {

    public static final int SINGLE_COOLDOWN_TICKS = 10;
    public static final double SINGLE_MAX_ANGLE_RAD = Math.toRadians(12.0);
    public static final int SINGLE_IMPACT_DELAY = 10;

    public static final int GRAND_CHARGE_TICKS = 20;
    public static final int GRAND_COOLDOWN_TICKS = 20;
    public static final int AFTERLIFE_IMPACT_DELAY = 8;

    private static final int GRAND_BASE_DELAY = 6;
    private static final int GRAND_STAGGER_TICKS = 3;
    private static final int AFTERLIFE_STAGGER_TICKS = 6;
    private static final int AFTERLIFE_SCAN_INTERVAL = 4;

    private static final double DEBT_EPSILON = 1.0E-5;
    private static final int PHASE_RECORD_COOLDOWN_TICKS = 10;
    private static final ResourceLocation FATE_MAX_HEALTH_PENALTY = AstralAddon.key("libra_fate_max_health");

    private static final Map<ServerLevel, List<PendingJudgment>> PENDING = new HashMap<>();
    private static final CooldownTracker PHASE_RECORD_COOLDOWNS = new CooldownTracker();

    public static double singleGlimmerCost() {
        return ModConfigAA.libraSingleGlimmerCost();
    }

    public static int grandStarCost() {
        return ModConfigAA.libraGrandStarCost();
    }

    public static double castRange() {
        return ModConfigAA.libraCastRange();
    }

    public static double afterlifeRange() {
        return ModConfigAA.libraAfterlifeRange();
    }

    public static boolean canUse(Player player) {
        return StellarMana.canUseEquipment(player);
    }

    public static boolean hasLibraInInventory(Player player) {
        if (player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA)) {
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            if (inv.items.get(i).is(ItemsAA.LIBRA)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static LivingEntity resolveAttacker(DamageSource source) {
        Entity candidate = source.getEntity();
        if (candidate == null) {
            candidate = source.getDirectEntity();
        }
        return unwrapLiving(candidate);
    }

    @Nullable
    public static LivingEntity unwrapLiving(@Nullable Entity entity) {
        if (entity instanceof PartEntity<?> part) {
            entity = part.getParent();
        }
        return entity instanceof LivingEntity living ? living : null;
    }

    public static void recordRawDamage(ServerPlayer player, DamageSource source, float rawDamage) {
        if (!player.isAlive() || player.isSpectator() || rawDamage <= 0F || !Float.isFinite(rawDamage)) return;
        if (!hasLibraInInventory(player) || !canUse(player)) return;
        if (source.is(DamageTypesAA.LIBRA_FATE)) return;

        LivingEntity attacker = resolveAttacker(source);
        if (attacker == null || attacker == player || !attacker.isAlive()) return;
        if (attacker instanceof Player other && !player.canHarmPlayer(other)) return;

        double maxHealth = Math.max(1.0D, player.getMaxHealth());
        double ratio = rawDamage / maxHealth;
        if (!Double.isFinite(ratio) || ratio <= DEBT_EPSILON) return;

        LibraDebt current = player.getData(AttachmentsAA.LIBRA_DEBT);
        player.setData(AttachmentsAA.LIBRA_DEBT, current.addEntityDebt(attacker.getUUID(), ratio));

        SoundsAA.playPersonal(player, SoundsAA.LIBRA_WEIGH, SoundSource.PLAYERS,
                0.38F, Mth.clamp(0.88F + (float) ratio * 0.28F, 0.85F, 1.35F));
        LibraEffect.weigh(player.getId(), attacker.getId(), attacker.getBoundingBox().getCenter(), (float) ratio)
                .sendEffect(player);
    }

    public static void recordPhaseImmuneDamage(ServerPlayer player, DamageSource source, float rawDamage) {
        if (!player.isAlive() || player.isSpectator() || rawDamage <= 0F || !Float.isFinite(rawDamage)) return;
        if (!hasLibraInInventory(player) || !canUse(player)) return;
        LivingEntity attacker = resolveAttacker(source);
        if (attacker == null || attacker == player || !attacker.isAlive()) return;
        if (!source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (player.invulnerableTime > 10 && rawDamage <= ((AccessorLivingEntity) player).astraladdon$getLastHurt()) {
                return;
            }
            UUID pairKey = new UUID(
                    player.getUUID().getMostSignificantBits() ^ attacker.getUUID().getMostSignificantBits(),
                    player.getUUID().getLeastSignificantBits() ^ attacker.getUUID().getLeastSignificantBits());
            if (!PHASE_RECORD_COOLDOWNS.tryAcquire(pairKey, player.serverLevel().getGameTime(), PHASE_RECORD_COOLDOWN_TICKS)) {
                return;
            }
        }
        recordRawDamage(player, source, rawDamage);
    }

    public static void castSingle(ServerPlayer player, int targetId) {
        if (!player.isAlive() || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.LIBRA)
                || !canUse(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (now < cast.nextSingleTick) return;

        LivingEntity target = null;
        if (targetId >= 0) {
            LivingEntity resolved = unwrapLiving(level.getEntity(targetId));
            if (resolved != null && isValidSingleTarget(player, resolved)) {
                target = resolved;
            }
        }
        if (target == null) {
            target = findCursorTarget(player, true);
        }
        if (target == null) return;

        LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
        double debt = state.entityDebt(target.getUUID());
        if (debt <= DEBT_EPSILON) {
            cast.nextSingleTick = now + 6;
            SoundsAA.play(level, target.getX(), target.getEyeY(), target.getZ(),
                    SoundsAA.LIBRA_INNOCENT, SoundSource.PLAYERS, 0.45F, 1.15F);
            LibraEffect.innocent(player.getId(), target.getId(), target.getBoundingBox().getCenter())
                    .sendToNearby(level, target.blockPosition());
            player.displayClientMessage(Component.translatable("message.astraladdon.libra.innocent"), true);
            return;
        }
        if (isPendingTarget(level, target.getUUID())) {
            return;
        }

        if (!StellarManaHandler.spend(player, singleGlimmerCost(), StellarManaSpendEffect.Style.SCALE_EQUINOX)) {
            SoundsAA.playInsufficient(player);
            return;
        }

        cast.nextSingleTick = now + SINGLE_COOLDOWN_TICKS;

        double payRatio = Math.min(1.0, debt);
        double overflow = target instanceof Player ? 0.0 : Math.max(0.0, debt - 1.0);
        ResourceLocation species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());

        enqueueJudgment(level, new PendingJudgment(
                player.getUUID(), target.getUUID(), species, payRatio, overflow,
                false, now + SINGLE_IMPACT_DELAY));

        SoundsAA.play(level, target.getX(), target.getEyeY(), target.getZ(),
                SoundsAA.LIBRA_CAST, SoundSource.PLAYERS, 0.78F, 1.0F);
        LibraEffect.singleCast(player.getId(), target.getId(), target.getBoundingBox().getCenter(),
                        (float) debt, SINGLE_IMPACT_DELAY)
                .sendToNearby(level, target.blockPosition());
    }

    public static boolean beginGrandChannel(ServerPlayer player) {
        if (!canUse(player)) return false;
        ServerLevel level = player.serverLevel();
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (level.getGameTime() < cast.nextGrandTick) return false;
        if (!StellarManaHandler.hasStars(player, grandStarCost())) {
            SoundsAA.playInsufficient(player);
            return false;
        }
        cast.grandActive = true;
        cast.grandCompleted = false;
        cast.grandTicks = 0;

        List<Integer> debtors = debtorIds(findNearbyDebtors(level, player, castRange()));
        SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.LIBRA_CHARGE, SoundSource.PLAYERS, 0.76F, 0.96F);
        LibraEffect.grandCharge(player.getId(), player.position(), 0, debtors)
                .sendToNearby(level, player.blockPosition());
        return true;
    }

    public static void tickGrandChannel(ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (!cast.grandActive) return;
        int starCost = grandStarCost();
        if (!player.isAlive() || player.isSpectator()
                || player.getUsedItemHand() != InteractionHand.MAIN_HAND
                || !player.getMainHandItem().is(ItemsAA.LIBRA)
                || !canUse(player)
                || !StellarManaHandler.hasStars(player, starCost)) {
            player.stopUsingItem();
            return;
        }

        ServerLevel level = player.serverLevel();
        cast.grandTicks++;
        List<LivingEntity> debtors = findNearbyDebtors(level, player, castRange());

        if (cast.grandTicks >= GRAND_CHARGE_TICKS) {
            cast.grandActive = false;
            cast.grandCompleted = true;
            if (debtors.isEmpty()) {
                SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                        SoundsAA.LIBRA_INNOCENT, SoundSource.PLAYERS, 0.55F, 1.05F);
                LibraEffect.grandEnd(player.getId(), player.position())
                        .sendToNearby(level, player.blockPosition());
                player.displayClientMessage(Component.translatable("message.astraladdon.libra.no_debtors"), true);
                player.stopUsingItem();
                return;
            }
            if (!StellarManaHandler.spendStars(player, starCost, StellarManaSpendEffect.Style.STAR_EQUINOX)) {
                SoundsAA.playInsufficient(player);
                LibraEffect.grandEnd(player.getId(), player.position())
                        .sendToNearby(level, player.blockPosition());
                player.stopUsingItem();
                return;
            }

            long now = level.getGameTime();
            cast.nextGrandTick = now + GRAND_COOLDOWN_TICKS;
            LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
            debtors.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(player)));

            List<Integer> verdictIds = new ArrayList<>(debtors.size());
            int index = 0;
            for (LivingEntity target : debtors) {
                double debt = state.entityDebt(target.getUUID());
                if (debt <= DEBT_EPSILON || isPendingTarget(level, target.getUUID())) continue;
                verdictIds.add(target.getId());

                double payRatio = Math.min(1.0, debt);
                double overflow = target instanceof Player ? 0.0 : Math.max(0.0, debt - 1.0);
                ResourceLocation species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
                int delay = GRAND_BASE_DELAY + index * GRAND_STAGGER_TICKS;
                enqueueJudgment(level, new PendingJudgment(
                        player.getUUID(), target.getUUID(), species, payRatio, overflow,
                        false, now + delay));
                LibraEffect.singleCast(player.getId(), target.getId(), target.getBoundingBox().getCenter(),
                                (float) debt, delay)
                        .sendToNearby(level, target.blockPosition());
                index++;
            }

            SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.LIBRA_VERDICT, SoundSource.PLAYERS, 0.95F, 1.0F);
            LibraEffect.grandVerdict(player.getId(), player.position(), verdictIds)
                    .sendToNearby(level, player.blockPosition());
            player.stopUsingItem();
            return;
        }

        if (cast.grandTicks % 2 == 0) {
            LibraEffect.grandCharge(player.getId(), player.position(), cast.grandTicks, debtorIds(debtors))
                    .sendToNearby(level, player.blockPosition());
        }
    }

    public static void endGrandChannel(ServerPlayer player) {
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (cast.grandActive && !cast.grandCompleted) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.LIBRA_CHARGE_CANCEL, SoundSource.PLAYERS, 0.50F, 1.0F);
            LibraEffect.grandEnd(player.getId(), player.position())
                    .sendToNearby(player.serverLevel(), player.blockPosition());
        }
        cast.grandActive = false;
        cast.grandCompleted = false;
        cast.grandTicks = 0;
    }

    public static void onPlayerAttackedTarget(ServerPlayer player, LivingEntity target) {
        if (!player.isAlive() || player.isSpectator() || target instanceof Player) return;
        if (!hasLibraInInventory(player) || !canUse(player)) return;
        tryTriggerAfterlife(player.serverLevel(), player, target, true);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isAlive() || player.isSpectator()) return;
        if (!hasLibraInInventory(player) || !canUse(player)) return;

        LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
        if (!state.hasSpeciesDebts()) return;

        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (now < cast.nextAfterlifeTick) return;
        if ((player.tickCount & (AFTERLIFE_SCAN_INTERVAL - 1)) != 0) return;

        scanAfterlifeTargets(level, player, state);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        List<PendingJudgment> queue = PENDING.get(level);
        if (queue == null || queue.isEmpty()) return;

        long now = level.getGameTime();
        List<PendingJudgment> ready = null;
        Iterator<PendingJudgment> it = queue.iterator();
        while (it.hasNext()) {
            PendingJudgment job = it.next();
            if (now < job.executeAt) continue;
            it.remove();
            if (ready == null) {
                ready = new ArrayList<>();
            }
            ready.add(job);
        }
        if (queue.isEmpty()) {
            PENDING.remove(level);
        }
        if (ready != null) {
            for (PendingJudgment job : ready) {
                executeJudgment(level, job);
            }
        }
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) return;
        UUID deadId = dead.getUUID();
        // Unjudged individual debts dissipate when the debtor dies by other means.
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
            if (state.entityDebt(deadId) > DEBT_EPSILON) {
                player.setData(AttachmentsAA.LIBRA_DEBT, state.removeEntityDebt(deadId));
            }
        }
    }

    @Nullable
    public static LivingEntity findCursorTarget(Player player, boolean preferDebtors) {
        Level level = player.level();
        double range = castRange();
        Vec3 eye = player.getEyePosition(1F);
        Vec3 look = player.getViewVector(1F).normalize();
        Vec3 rayEnd = eye.add(look.scale(range));
        double pad = range * Math.sin(SINGLE_MAX_ANGLE_RAD) + 4.0;
        AABB searchBounds = new AABB(eye, rayEnd).inflate(pad);
        LibraDebt debtState = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);

        LivingEntity bestDebtor = null;
        double bestDebtorScore = Double.MAX_VALUE;
        LivingEntity bestAny = null;
        double bestAnyScore = Double.MAX_VALUE;

        Set<UUID> seen = new HashSet<>();
        for (Entity raw : level.getEntities(player, searchBounds, entity -> true)) {
            LivingEntity candidate = unwrapLiving(raw);
            if (candidate == null || !seen.add(candidate.getUUID()) || !RainySeasonCombat.canHit(player, candidate)) {
                continue;
            }
            double score = cursorScore(level, player, eye, look, rayEnd, range, candidate);
            if (score >= Double.MAX_VALUE) continue;

            if (score < bestAnyScore) {
                bestAnyScore = score;
                bestAny = candidate;
            }
            if (preferDebtors && debtState != null && debtState.entityDebt(candidate.getUUID()) > DEBT_EPSILON
                    && score < bestDebtorScore) {
                bestDebtorScore = score;
                bestDebtor = candidate;
            }
        }
        return bestDebtor != null ? bestDebtor : bestAny;
    }

    public static boolean isValidSingleTarget(Player player, LivingEntity target) {
        if (!RainySeasonCombat.canHit(player, target)) return false;
        double range = castRange();
        Vec3 eye = player.getEyePosition(1F);
        Vec3 look = player.getViewVector(1F).normalize();
        Vec3 rayEnd = eye.add(look.scale(range));
        return cursorScore(player.level(), player, eye, look, rayEnd, range, target) < Double.MAX_VALUE;
    }

    public static void clearPlayerState(ServerPlayer player) {
        endGrandChannel(player);
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayerState(player);
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PENDING.remove(level);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        PENDING.clear();
        PHASE_RECORD_COOLDOWNS.clear();
    }

    private static void scanAfterlifeTargets(ServerLevel level, ServerPlayer player, LibraDebt state) {
        double closeRadius = afterlifeRange();
        double closeSqr = closeRadius * closeRadius;
        double scanRadius = Math.max(64.0, closeRadius);
        AABB scanBounds = player.getBoundingBox().inflate(scanRadius);
        LivingEntity best = null;
        double bestDistSqr = Double.MAX_VALUE;

        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, scanBounds, entity -> {
            if (entity instanceof Player || !entity.isAlive() || !RainySeasonCombat.canHit(player, entity)) {
                return false;
            }
            if (state.speciesDebt(entity.getType()) <= DEBT_EPSILON) return false;
            return !isPendingTarget(level, entity.getUUID());
        })) {
            double distSqr = candidate.distanceToSqr(player);
            boolean triggered = distSqr <= closeSqr
                    || candidate.getLastHurtByMob() == player
                    || hasAggroOn(candidate, player);
            if (triggered && distSqr < bestDistSqr) {
                bestDistSqr = distSqr;
                best = candidate;
            }
        }

        if (best != null) {
            tryTriggerAfterlife(level, player, best, false);
        }
    }

    private static boolean hasAggroOn(LivingEntity entity, ServerPlayer player) {
        if (entity instanceof Mob mob && mob.getTarget() == player) {
            return true;
        }
        Brain<?> brain = entity.getBrain();
        if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            return brain.getMemory(MemoryModuleType.ATTACK_TARGET).map(target -> target == player).orElse(false);
        }
        return false;
    }

    private static void tryTriggerAfterlife(ServerLevel level, ServerPlayer player, LivingEntity target,
                                            boolean ignoreStagger) {
        if (target instanceof Player || !target.isAlive() || !RainySeasonCombat.canHit(player, target)) return;
        if (isPendingTarget(level, target.getUUID())) return;

        long now = level.getGameTime();
        CastState cast = player.getData(AttachmentsAA.LIBRA_CAST);
        if (!ignoreStagger && now < cast.nextAfterlifeTick) return;

        ResourceLocation species = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
        double speciesDebt = state.speciesDebt(species);
        if (speciesDebt <= DEBT_EPSILON) return;

        double payRatio = Math.min(1.0, speciesDebt);
        player.setData(AttachmentsAA.LIBRA_DEBT, state.subtractSpeciesDebt(species, payRatio));
        cast.nextAfterlifeTick = now + AFTERLIFE_STAGGER_TICKS;

        enqueueJudgment(level, new PendingJudgment(
                player.getUUID(), target.getUUID(), species, payRatio, 0.0,
                true, now + AFTERLIFE_IMPACT_DELAY));

        SoundsAA.play(level, target.getX(), target.getEyeY(), target.getZ(),
                SoundsAA.LIBRA_AFTERLIFE, SoundSource.PLAYERS, 0.72F, 0.96F + level.random.nextFloat() * 0.12F);
        LibraEffect.afterlifeCast(player.getId(), target.getId(), target.getBoundingBox().getCenter(),
                        (float) payRatio, AFTERLIFE_IMPACT_DELAY)
                .sendToNearby(level, target.blockPosition());
    }

    private static void executeJudgment(ServerLevel level, PendingJudgment job) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(job.ownerId);
        Entity rawTarget = level.getEntity(job.targetId);
        LivingEntity target = unwrapLiving(rawTarget);

        if (target == null || !target.isAlive()) {
            if (owner != null) {
                if (job.isAfterlife) {
                    // Refund unpaid afterlife karma if the target vanished before impact.
                    LibraDebt state = owner.getData(AttachmentsAA.LIBRA_DEBT);
                    owner.setData(AttachmentsAA.LIBRA_DEBT, state.addSpeciesDebt(job.species, job.payRatio));
                } else if (job.overflow > DEBT_EPSILON) {
                    LibraDebt state = owner.getData(AttachmentsAA.LIBRA_DEBT);
                    owner.setData(AttachmentsAA.LIBRA_DEBT, state.addSpeciesDebt(job.species, job.overflow));
                }
            }
            return;
        }

        Vec3 impactPos = target.getBoundingBox().getCenter();
        int ownerNetId = owner != null ? owner.getId() : -1;
        LibraEffect.equinoxCut(ownerNetId, target.getId(), impactPos, (float) job.payRatio, job.isAfterlife)
                .sendToNearby(level, BlockPos.containing(impactPos));
        SoundsAA.play(level, impactPos.x, impactPos.y, impactPos.z,
                SoundsAA.LIBRA_BALANCE, SoundSource.PLAYERS,
                0.88F, job.isAfterlife ? 0.92F : 1.04F);

        if (owner != null && !job.isAfterlife) {
            LibraDebt state = owner.getData(AttachmentsAA.LIBRA_DEBT);
            owner.setData(AttachmentsAA.LIBRA_DEBT,
                    state.subtractEntityDebt(job.targetId, job.payRatio + job.overflow));
        }

        applyFateDamage(level, owner, target, job.payRatio);

        if (job.overflow > DEBT_EPSILON && owner != null && !(target instanceof Player)) {
            LibraDebt state = owner.getData(AttachmentsAA.LIBRA_DEBT);
            owner.setData(AttachmentsAA.LIBRA_DEBT, state.addSpeciesDebt(job.species, job.overflow));
            LibraEffect.karmaSeed(owner.getId(), impactPos, (float) job.overflow)
                    .sendToNearby(level, BlockPos.containing(impactPos));
        }
    }

    private static void applyFateDamage(ServerLevel level, @Nullable ServerPlayer owner,
                                        LivingEntity target, double payRatio) {
        if (payRatio <= DEBT_EPSILON || !target.isAlive()) return;
        DamageSource fateSource = DamageTypesAA.source(level, DamageTypesAA.LIBRA_FATE, owner);

        if (target instanceof Player victim) {
            if (victim.isCreative() || victim.isSpectator() || victim.isInvulnerableTo(fateSource)) return;
            if (owner != null && !owner.canHarmPlayer(victim)) return;
            // Players never lose max health; apply unmitigable current health damage only.
            float amount = (float) Math.max(0.01D, victim.getMaxHealth() * payRatio);
            float healthBefore = victim.getHealth();
            AstralBladeCombat.hurtIndependently(victim, fateSource, amount);
            if (victim.isAlive()) {
                float expected = Math.max(0F, healthBefore - amount);
                if (victim.getHealth() > expected + 0.01F) {
                    victim.setHealth(expected);
                    if (expected <= 0F) {
                        victim.die(fateSource);
                    }
                }
            }
            return;
        }

        // Non-player entities lose max health permanently alongside equal fate damage.
        AttributeInstance maxAttr = target.getAttribute(Attributes.MAX_HEALTH);
        double prevPenalty = Mth.clamp(target.getData(AttachmentsAA.LIBRA_FATE_LOSS), 0.0, 1.0);
        if (maxAttr != null && maxAttr.hasModifier(FATE_MAX_HEALTH_PENALTY)) {
            maxAttr.removeModifier(FATE_MAX_HEALTH_PENALTY);
        }
        double fullMax = maxAttr != null ? Math.max(1.0D, maxAttr.getValue()) : Math.max(1.0D, target.getMaxHealth());
        double nextPenalty = Mth.clamp(prevPenalty + payRatio, 0.0, 1.0);
        target.setData(AttachmentsAA.LIBRA_FATE_LOSS, nextPenalty);

        float fateAmount = (float) (fullMax * payRatio);
        float desiredHealth = Math.max(0F, target.getHealth() - fateAmount);
        boolean lethal = nextPenalty >= 0.9999D || desiredHealth <= 0.001F;

        if (owner != null) {
            target.setLastHurtByPlayer(owner);
        }

        if (lethal) {
            if (maxAttr != null) {
                maxAttr.addOrReplacePermanentModifier(new AttributeModifier(
                        FATE_MAX_HEALTH_PENALTY, -0.9999D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            float lethalDamage = Math.max(fateAmount, target.getHealth() + 20F);
            hurtTarget(target, fateSource, lethalDamage);
            if (target.isAlive()) {
                target.setHealth(0F);
                target.die(fateSource);
            }
        } else {
            if (maxAttr != null) {
                maxAttr.addOrReplacePermanentModifier(new AttributeModifier(
                        FATE_MAX_HEALTH_PENALTY, -nextPenalty, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            float newMax = target.getMaxHealth();
            float clampedTargetHealth = Math.min(newMax, desiredHealth);
            float hitAmount = Math.max(0.01F, target.getHealth() - clampedTargetHealth);
            hurtTarget(target, fateSource, hitAmount);
            if (target.isAlive()) {
                if (target.getHealth() > clampedTargetHealth + 0.01F) {
                    target.setHealth(clampedTargetHealth);
                }
                if (target.getHealth() <= 0F) {
                    target.die(fateSource);
                }
            }
        }
    }

    private static void hurtTarget(LivingEntity target, DamageSource source, float amount) {
        if (target instanceof EnderDragon dragon) {
            dragon.hurt(dragon.head, source, amount);
            return;
        }
        AstralBladeCombat.hurtIndependently(target, source, amount);
    }

    private static List<LivingEntity> findNearbyDebtors(ServerLevel level, ServerPlayer player, double radius) {
        LibraDebt state = player.getData(AttachmentsAA.LIBRA_DEBT);
        if (!state.hasEntityDebts()) return List.of();
        double radiusSqr = radius * radius;
        AABB bounds = player.getBoundingBox().inflate(radius);
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, bounds, candidate ->
                candidate != player && candidate.isAlive()
                        && RainySeasonCombat.canHit(player, candidate)
                        && state.entityDebt(candidate.getUUID()) > DEBT_EPSILON
                        && !isPendingTarget(level, candidate.getUUID()))) {
            if (entity.distanceToSqr(player) <= radiusSqr) {
                result.add(entity);
            }
        }
        return result;
    }

    private static List<Integer> debtorIds(List<LivingEntity> debtors) {
        if (debtors.isEmpty()) return List.of();
        List<Integer> ids = new ArrayList<>(debtors.size());
        for (LivingEntity entity : debtors) {
            ids.add(entity.getId());
        }
        return ids;
    }

    private static double cursorScore(Level level, Player player, Vec3 eye, Vec3 look, Vec3 rayEnd,
                                      double maxRange, LivingEntity candidate) {
        Vec3 center = candidate.getBoundingBox().getCenter();
        Vec3 offset = center.subtract(eye);
        double dist = offset.length();
        if (dist > maxRange || dist < 1.0E-4) return Double.MAX_VALUE;

        AABB box = candidate.getBoundingBox().inflate(0.35);
        boolean directClip = box.contains(eye) || box.clip(eye, rayEnd).isPresent();
        double effectiveAngle = 0.0;
        if (!directClip) {
            double cos = Mth.clamp(look.dot(offset.scale(1.0 / dist)), -1.0, 1.0);
            double angularHalfWidth = Math.atan2(candidate.getBbWidth() * 0.5 + 0.3, dist);
            effectiveAngle = Math.max(0.0, Math.acos(cos) - angularHalfWidth);
            if (effectiveAngle > SINGLE_MAX_ANGLE_RAD) return Double.MAX_VALUE;
        }
        if (!hasLineOfSight(level, player, eye, candidate)) return Double.MAX_VALUE;
        return directClip ? dist * 0.0005 : 0.05 + effectiveAngle + dist * 0.0004;
    }

    private static boolean hasLineOfSight(Level level, Player player, Vec3 eye, LivingEntity target) {
        return level.clip(new ClipContext(eye, target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
                || level.clip(new ClipContext(eye, target.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static void enqueueJudgment(ServerLevel level, PendingJudgment job) {
        PENDING.computeIfAbsent(level, ignored -> new ArrayList<>()).add(job);
    }

    private static boolean isPendingTarget(ServerLevel level, UUID targetId) {
        List<PendingJudgment> queue = PENDING.get(level);
        if (queue == null) return false;
        for (PendingJudgment job : queue) {
            if (job.targetId.equals(targetId)) return true;
        }
        return false;
    }

    public static class CastState {

        private long nextSingleTick = Long.MIN_VALUE;
        private long nextGrandTick = Long.MIN_VALUE;
        private long nextAfterlifeTick = Long.MIN_VALUE;
        private int grandTicks;
        private boolean grandActive;
        private boolean grandCompleted;
    }

    private record PendingJudgment(
            UUID ownerId,
            UUID targetId,
            ResourceLocation species,
            double payRatio,
            double overflow,
            boolean isAfterlife,
            long executeAt) {}
}
