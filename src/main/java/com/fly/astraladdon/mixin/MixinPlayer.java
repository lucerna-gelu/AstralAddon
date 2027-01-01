package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.spectral.SpectralMovement;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class MixinPlayer {

    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralKeepStandingPose(Pose pose, CallbackInfoReturnable<Boolean> cir) {
        Player self = MiscUtil.cast(this);
        if ((pose == Pose.STANDING || pose == Pose.CROUCHING || pose == Pose.SWIMMING)
                && SpectralMovement.canStandWhilePhasing(self)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void astraladdon$blockActivityExhaustion(float exhaustion, CallbackInfo ci) {
        Player self = MiscUtil.cast(this);
        if (StarblessedAnkhItem.isActive(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "isPushedByFluid", at = @At("HEAD"), cancellable = true)
    private void astraladdon$ignoreFluidCurrents(CallbackInfoReturnable<Boolean> cir) {
        Player self = MiscUtil.cast(this);
        if (StarblessedAnkhItem.isActive(self)) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = "attack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 astraladdon$keepMomentumOnMelee(Vec3 vec, double x, double y, double z, Operation<Vec3> original) {
        Player self = MiscUtil.cast(this);
        if (StarblessedAnkhItem.isActive(self)) {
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
