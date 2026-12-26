package com.fly.astraladdon.common.item;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.lib.DataComponentsAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.network.DimmedStarEffectPacket;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityArtifact;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single evolving star item spanning four awakening stages via {@link DataComponentsAA#GUIDING_STAR_STAGE}:
 * <ul>
 *   <li>0 — 黯淡 (Dim), named 「黯淡之星」: carry in inventory while stabilizing any Artifact.</li>
 *   <li>1 — 微光 (Glimmer), named 「黯淡之星」: drop near a Lumen Network to draw all 14 Lumens (500 mB each).</li>
 *   <li>2 — 清辉 (Lustre), named 「黯淡之星」: drop beneath simultaneous Focus Crystal beams of all 5 Bright Constellations.</li>
 *   <li>3 — 明耀 (Radiant, default), named 「引导之星」: opens the midnight Astral Stairway ritual (never consumed).</li>
 * </ul>
 */
public final class GuidingStarItem extends Item {
    public static final ResourceLocation STAGE_PROPERTY = AstralAddon.key("star_stage");
    public static final int STAGE_DIM = 0;
    public static final int STAGE_GLIMMER = 1;
    public static final int STAGE_LUSTRE = 2;
    public static final int STAGE_RADIANT = 3;

    /** All 14 Astral Sorcery 2.0.3 Lumens (5 elementary + 8 advanced + prismatic). */
    public static final List<LumenAS.DeferredLumen<?>> REQUIRED_LUMENS = List.of(
            LumenAS.AEVITAS,
            LumenAS.ARMARA,
            LumenAS.DISCIDIA,
            LumenAS.EVORSIO,
            LumenAS.VICIO,
            LumenAS.VIREL,
            LumenAS.SOLYN,
            LumenAS.NULLAE,
            LumenAS.CALDOR,
            LumenAS.HYLE,
            LumenAS.DYNAMIS,
            LumenAS.AION,
            LumenAS.AKASHA,
            LumenAS.PRISMATIC
    );

    private static final int[] STAGE_COLORS = {
            0x8A95A8, // 黯淡
            0x8BB8EB, // 微光
            0xB2E2FF, // 清辉
            0xF7E19C  // 明耀
    };

    public GuidingStarItem(Properties properties) {
        super(properties);
    }

    public static int getStage(ItemStack stack) {
        Integer value = stack.get(DataComponentsAA.GUIDING_STAR_STAGE);
        return value == null ? STAGE_RADIANT : Mth.clamp(value, STAGE_DIM, STAGE_RADIANT);
    }

    public static boolean isAwakened(ItemStack stack) {
        return getStage(stack) >= STAGE_RADIANT;
    }

    public static ItemStack createStageStack(int stage) {
        return withStage(ItemsAA.GUIDING_STAR.toStack(), stage);
    }

    public static ItemStack withStage(ItemStack base, int stage) {
        ItemStack stack = base.copy();
        int clamped = Mth.clamp(stage, STAGE_DIM, STAGE_RADIANT);
        if (clamped == STAGE_RADIANT) {
            stack.remove(DataComponentsAA.GUIDING_STAR_STAGE);
        } else {
            stack.set(DataComponentsAA.GUIDING_STAR_STAGE, clamped);
        }
        if (clamped != STAGE_GLIMMER) {
            stack.remove(DataComponentsAA.GUIDING_STAR_LUMENS);
        }
        return stack;
    }

    public static Map<ResourceLocation, Integer> getAbsorbedLumens(ItemStack stack) {
        Map<ResourceLocation, Integer> raw = stack.get(DataComponentsAA.GUIDING_STAR_LUMENS);
        if (raw == null || raw.isEmpty()) return Collections.emptyMap();
        return raw;
    }

    public static int getAbsorbedLumenAmount(ItemStack stack, ResourceLocation lumenId) {
        return Math.max(0, getAbsorbedLumens(stack).getOrDefault(lumenId, 0));
    }

    public static int addAbsorbedLumen(ItemStack stack, ResourceLocation lumenId, int delta, int cap) {
        Map<ResourceLocation, Integer> map = new LinkedHashMap<>(getAbsorbedLumens(stack));
        int updated = Math.min(cap, Math.max(0, map.getOrDefault(lumenId, 0)) + delta);
        map.put(lumenId, updated);
        stack.set(DataComponentsAA.GUIDING_STAR_LUMENS, map);
        return updated;
    }

    public static int countCompletedLumens(ItemStack stack, int targetPerType) {
        Map<ResourceLocation, Integer> map = getAbsorbedLumens(stack);
        int completed = 0;
        for (LumenAS.DeferredLumen<?> holder : REQUIRED_LUMENS) {
            if (map.getOrDefault(holder.getId(), 0) >= targetPerType) {
                completed++;
            }
        }
        return completed;
    }

    /** Called by ArtifactStabilizeMixin when any Artifact becomes STABLE in the world. */
    public static void onArtifactStabilized(ServerLevel level, ItemEntityArtifact artifact) {
        ServerPlayer target = null;
        if (artifact.getOwner() instanceof ServerPlayer owner && hasDimStageStar(owner)) {
            target = owner;
        }
        if (target == null) {
            double bestDistSq = 32.0 * 32.0;
            for (ServerPlayer candidate : level.players()) {
                double dSq = candidate.distanceToSqr(artifact);
                if (dSq <= bestDistSq && hasDimStageStar(candidate)) {
                    bestDistSq = dSq;
                    target = candidate;
                }
            }
        }
        if (target == null) return;
        awakenDimmedStarInInventory(level, target);
    }

    /** Upgrades one Stage-0 Dimmed Star in the player's inventory to Stage-1 (微光) with particles & chimes. */
    public static boolean awakenDimmedStarInInventory(ServerLevel level, ServerPlayer target) {
        for (int i = 0; i < target.getInventory().getContainerSize(); i++) {
            ItemStack slot = target.getInventory().getItem(i);
            if (slot.is(ItemsAA.GUIDING_STAR) && getStage(slot) == STAGE_DIM) {
                target.getInventory().setItem(i, withStage(slot, STAGE_GLIMMER));
                target.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.85F, 1.20F);
                target.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.85F, 1.25F);
                PacketDistributor.sendToPlayersNear(level, null, target.getX(), target.getY(), target.getZ(), 48.0,
                        DimmedStarEffectPacket.artifactAwaken(target.position()));
                PacketDistributor.sendToPlayer(target, DimmedStarEffectPacket.artifactAwaken(target.position()));
                return true;
            }
        }
        return false;
    }

    private static boolean hasDimStageStar(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack slot = player.getInventory().getItem(i);
            if (slot.is(ItemsAA.GUIDING_STAR) && getStage(slot) == STAGE_DIM) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return isAwakened(stack) ? "item.astraladdon.guiding_star" : "item.astraladdon.dimmed_star";
    }

    @Override
    public boolean hasCustomEntity(ItemStack stack) {
        return !isAwakened(stack);
    }

    @Override
    @Nullable
    public Entity createEntity(Level level, Entity location, ItemStack stack) {
        if (isAwakened(stack)) return null;
        DimmedStarItemEntity entity = new DimmedStarItemEntity(EntitiesAA.DIMMED_STAR.get(), level);
        entity.setPos(location.getX(), location.getY(), location.getZ());
        entity.setDeltaMovement(location.getDeltaMovement());
        entity.setItem(stack.copy());
        if (location instanceof ItemEntity original) {
            entity.setReplacedEntity(original);
            Entity owner = original.getOwner();
            if (owner != null) {
                entity.setThrower(owner);
                entity.setPickUpDelay(20);
            } else {
                entity.setPickUpDelay(10);
            }
        }
        return entity;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }

        int stage = getStage(stack);
        if (stage < STAGE_RADIANT) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                PacketDistributor.sendToPlayer(serverPlayer, GuidingStarFeedbackPacket.whisper(
                        "guiding_star.astraladdon.trial." + stage + ".whisper",
                        "guiding_star.astraladdon.trial." + stage + ".hint"));
                serverPlayer.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.72F,
                        1.05F + stage * 0.12F);
                serverPlayer.getCooldowns().addCooldown(this, 30);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            return GuidingStarRitual.tryBeginFromUse(serverPlayer, hand, stack)
                    ? InteractionResultHolder.sidedSuccess(stack, false)
                    : InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int stage = getStage(stack);
        lines.add(Component.translatable("item.astraladdon.guiding_star.stage." + stage)
                .withColor(STAGE_COLORS[stage]));
    }
}
