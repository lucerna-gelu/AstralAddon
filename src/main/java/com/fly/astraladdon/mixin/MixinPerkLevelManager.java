package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.guidingstar.Sovereign;
import hellfirepvp.astralsorcery.common.perk.PerkLevelManager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.LogicalSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PerkLevelManager.class, remap = false)
public abstract class MixinPerkLevelManager {

    @Unique private static final long ASTRALADDON$FLAT_STEP_EXP = 8_000L;

    @Shadow public abstract int getMaxLevel(LogicalSide side, Player player);
    @Shadow public abstract int getLevel(double xp, Player player, LogicalSide side);
    @Shadow public abstract long getExpForLevel(int level, Player player, LogicalSide side);

    @Inject(method = "getExpForLevel", at = @At("HEAD"), cancellable = true)
    private void astraladdon$xp(int level, Player player, LogicalSide side, CallbackInfoReturnable<Long> cir) {
        int cap = this.getMaxLevel(side, player);
        if (level > cap && Sovereign.crowned(player)) {
            cir.setReturnValue(this.astraladdon$threshold(level, cap, player, side));
        }
    }

    @Inject(method = "getLevel(DLnet/minecraft/world/entity/player/Player;Lnet/neoforged/fml/LogicalSide;)I",
            at = @At("RETURN"), cancellable = true)
    private void astraladdon$level(double xp, Player player, LogicalSide side, CallbackInfoReturnable<Integer> cir) {
        int cap = this.getMaxLevel(side, player);
        if (cir.getReturnValueI() < cap || !Sovereign.crowned(player)) return;
        long base = this.getExpForLevel(cap, player, side);
        if (xp < base) return;
        long extra = (long) Math.floor((xp - base) / (double) ASTRALADDON$FLAT_STEP_EXP);
        cir.setReturnValue((int) Math.min(Integer.MAX_VALUE, (long) cap + 1L + extra));
    }

    @Inject(method = "getNextLevelPercent", at = @At("HEAD"), cancellable = true)
    private void astraladdon$bar(double xp, Player player, LogicalSide side, CallbackInfoReturnable<Float> cir) {
        if (!Sovereign.crowned(player)) return;
        int cap = this.getMaxLevel(side, player);
        int level = this.getLevel(xp, player, side);
        if (level < cap) return;
        long prev = level == cap ? (cap <= 1 ? 0L : this.getExpForLevel(cap - 1, player, side))
                : this.astraladdon$threshold(level - 1, cap, player, side);
        long next = this.astraladdon$threshold(level, cap, player, side);
        cir.setReturnValue((float) ((xp - prev) / (double) Math.max(1L, next - prev)));
    }

    // Past the finite cap table, crowned players advance at a flat 8,000 XP per level.
    @Unique
    private long astraladdon$threshold(int level, int cap, Player player, LogicalSide side) {
        if (level <= 0) return 0L;
        long base = this.getExpForLevel(cap, player, side);
        return base + Math.max(0L, (long) level - cap) * ASTRALADDON$FLAT_STEP_EXP;
    }
}
