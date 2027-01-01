package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.item.NightHunterCrownItem;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.DataMapsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public class NightHunterCombat {

    private static final int AIM_TIMEOUT = 15;
    private static final double VOLLEY_RADIUS = 4.0;
    private static final Vec3 DOWN = new Vec3(0, -1, 0);

    public static double focusCost() {
        return ModConfigAA.nightHunterFocusGlimmerCost();
    }

    public static double volleyCostPerTick() {
        return ModConfigAA.nightHunterVolleyGlimmerPerTick();
    }

    public static int drawTicks(ItemStack bow) {
        Integer ticks = bow.getItemHolder().getData(DataMapsAA.BOW_DRAW_TICKS);
        return ticks == null ? BowItem.MAX_DRAW_DURATION : ticks;
    }

    @Nullable
    public static Mode availableMode(Player player, ItemStack weapon) {
        if (!(weapon.getItem() instanceof BowItem bow) || !player.isAlive() || player.isSpectator()
                || !StellarMana.canUseEquipment(player)) {
            return null;
        }
        ItemStack crown = NightHunterCrownItem.find(player);
        if (crown.isEmpty() || !bow.getAllSupportedProjectiles(weapon).test(ItemsAA.STARLIGHT_ARROW.toStack())
                || !ProjectileWeaponItem.getHeldProjectile(player, bow.getSupportedHeldProjectiles(weapon)).isEmpty()) {
            return null;
        }
        return NightHunterCrownItem.isVolley(crown) ? Mode.VOLLEY : Mode.FOCUS;
    }

    public static boolean hasGlimmer(Player player, Mode mode) {
        return StellarManaHandler.availableGlimmer(player) + 1.0E-6 >= (mode == Mode.FOCUS ? focusCost() : volleyCostPerTick());
    }

    public static void updateAim(ServerPlayer player, InteractionHand hand, Mode mode, int targetId) {
        CastState cast = player.getData(AttachmentsAA.NIGHT_HUNTER);
        if (targetId < 0) {
            if (cast.mode == mode) {
                cast.clearAim();
            }
            return;
        }
        ItemStack bow = player.getItemInHand(hand);
        if (availableMode(player, bow) != mode || (mode == Mode.FOCUS
                && (!player.isUsingItem() || player.getUseItem() != bow))) {
            return;
        }
        ServerLevel level = player.serverLevel();
        boolean sameCast = cast.mode == mode && cast.bow == bow && cast.hand == hand
                && cast.dimension == level.dimension() && level.getGameTime() - cast.lastAimTick <= AIM_TIMEOUT;
        boolean keeping = sameCast && cast.targetId == targetId;
        if (!(level.getEntity(targetId) instanceof LivingEntity target) || !validTarget(player, target, mode, keeping)) {
            return;
        }
        if (cast.dimension != level.dimension()) {
            cast.nextArrowTick = level.getGameTime();
        }
        cast.dimension = level.dimension();
        cast.bow = bow;
        cast.hand = hand;
        cast.mode = mode;
        cast.targetId = targetId;
        cast.lastAimTick = level.getGameTime();
    }

    public static boolean validTarget(Player player, LivingEntity target, Mode mode, boolean keeping) {
        return RainySeasonCombat.isValidLockedTarget(player, target,
                keeping ? RainySeasonCombat.LOCK_KEEP_RANGE : RainySeasonCombat.LOCK_RANGE,
                keeping ? RainySeasonCombat.LOCK_KEEP_ANGLE_RAD : RainySeasonCombat.LOCK_MAX_ANGLE_RAD,
                mode == Mode.FOCUS && !keeping);
    }

    @Nullable
    public static LivingEntity focusTarget(ServerPlayer player, ItemStack bow) {
        CastState cast = player.getExistingDataOrNull(AttachmentsAA.NIGHT_HUNTER);
        ServerLevel level = player.serverLevel();
        if (cast != null && cast.mode == Mode.FOCUS && cast.bow == bow && cast.dimension == level.dimension()
                && level.getGameTime() - cast.lastAimTick <= AIM_TIMEOUT
                && level.getEntity(cast.targetId) instanceof LivingEntity target && validTarget(player, target, Mode.FOCUS, true)) {
            return target;
        }
        return RainySeasonCombat.findCursorTarget(player);
    }

    public static void tickVolley(ServerPlayer player) {
        CastState cast = player.getExistingDataOrNull(AttachmentsAA.NIGHT_HUNTER);
        if (cast == null || cast.mode != Mode.VOLLEY) return;
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (cast.dimension != level.dimension() || now - cast.lastAimTick > AIM_TIMEOUT
                || player.getItemInHand(cast.hand) != cast.bow || player.isUsingItem()
                || availableMode(player, cast.bow) != Mode.VOLLEY
                || !(level.getEntity(cast.targetId) instanceof LivingEntity target)
                || !validTarget(player, target, Mode.VOLLEY, true)) {
            cast.clearAim();
            return;
        }
        if (rainOrigin(player, target.getBoundingBox().getCenter(), DOWN, 7) == null) return;
        StellarManaSpendEffect.Style hudStyle = now % 6 == 0 ? StellarManaSpendEffect.Style.STAR_DRIZZLE : null;
        if (!StellarManaHandler.spend(player, volleyCostPerTick(), hudStyle)) {
            cast.clearAim();
            return;
        }
        if (now < cast.nextArrowTick) return;
        double interval = Math.max(1.0, drawTicks(cast.bow) * (0.09 + level.random.nextDouble() * 0.04));
        cast.nextArrowTick = Math.max(cast.nextArrowTick, now - 1.0) + interval;
        rainOn(player, cast.bow, target);
    }

    private static void rainOn(ServerPlayer player, ItemStack bow, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        RandomSource rand = level.random;
        boolean aimed = rand.nextFloat() < 0.4F;
        double radius = (aimed ? 0.32 : VOLLEY_RADIUS) * Math.sqrt(rand.nextDouble());
        double angle = rand.nextDouble() * Math.TAU;
        Vec3 end = target.getBoundingBox().getCenter().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
        double bearing = rand.nextDouble() * Math.TAU;
        double slope = aimed ? 0.04 + rand.nextDouble() * 0.28 : 0.12 + rand.nextDouble() * 0.64;
        Vec3 direction = new Vec3(Math.cos(bearing) * slope, -1, Math.sin(bearing) * slope).normalize();
        Vec3 start = rainOrigin(player, end, direction, 7 + 4 * rand.nextDouble());
        if (start == null) return;
        float speed = 1.15F + rand.nextFloat() * 0.42F;
        StarlightArrowProjectile.rain(player, bow, start, direction, speed);
    }

    @Nullable
    private static Vec3 rainOrigin(ServerPlayer player, Vec3 end, Vec3 direction, double height) {
        ServerLevel level = player.serverLevel();
        Vec3 peak = end.subtract(direction.scale(height / -direction.y));
        if (!level.hasChunkAt(BlockPos.containing(end)) || !level.hasChunkAt(BlockPos.containing(peak))) return null;
        BlockHitResult roof = level.clip(new ClipContext(end, peak, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        Vec3 start = roof.getType() == HitResult.Type.MISS ? peak : roof.getLocation().add(direction.scale(0.14));
        return start.y - end.y >= 0.35 ? start : null;
    }

    public enum Mode {
        FOCUS,
        VOLLEY
    }

    public static class CastState {

        private int targetId = -1;
        private InteractionHand hand;
        private ItemStack bow = ItemStack.EMPTY;
        private ResourceKey<Level> dimension;
        private Mode mode;
        private long lastAimTick;
        private double nextArrowTick;

        private void clearAim() {
            this.targetId = -1;
            this.bow = ItemStack.EMPTY;
            this.mode = null;
        }
    }
}
