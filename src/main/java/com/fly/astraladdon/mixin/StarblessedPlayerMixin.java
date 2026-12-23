package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class StarblessedPlayerMixin {
    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void astraladdon$blockActivityExhaustion(float exhaustion, CallbackInfo ci) {
        if (StarblessedAnkhItem.isActive((Player) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void astraladdon$ignoreFluidCurrents(CallbackInfoReturnable<Boolean> cir) {
        if (StarblessedAnkhItem.isActive((Player) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "attack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 astraladdon$keepMomentumOnMelee(Vec3 vec, double x, double y, double z, Operation<Vec3> original) {
        if (StarblessedAnkhItem.isActive((Player) (Object) this)) {
            return vec;
        }
        return original.call(vec, x, y, z);
    }

    @WrapWithCondition(method = "attack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setSprinting(Z)V"))
    private boolean astraladdon$keepSprintOnMelee(Player self, boolean sprinting) {
        return sprinting || !StarblessedAnkhItem.isActive(self);
    }
}
