package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.event.handler.RadiancePrismInputHandler;
import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.spectral.SpectralMovement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer {

    @ModifyExpressionValue(method = {"aiStep", "canStartSprinting"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean astraladdon$allowUnrestrictedItemUse(boolean usingItem) {
        LocalPlayer self = MiscUtil.cast(this);
        return usingItem && !RadiancePrismInputHandler.channeling(self) && !StarblessedAnkhItem.isActive(self);
    }

    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUnderWater()Z"))
    private boolean astraladdon$keepSprintInShallowWater(boolean underWater) {
        if (underWater) return true;
        LocalPlayer self = MiscUtil.cast(this);
        return self.isInWater() && StarblessedAnkhItem.isActive(self);
    }

    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;canStartSwimming()Z"))
    private boolean astraladdon$keepSprintInShallowFluid(boolean canStartSwimming) {
        if (canStartSwimming) return true;
        LocalPlayer self = MiscUtil.cast(this);
        return self.isInFluidType((fluidType, height) -> height > 0D && self.canSwimInFluidType(fluidType))
                && StarblessedAnkhItem.isActive(self);
    }

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralSkipWallPushOut(double x, double z, CallbackInfo ci) {
        LocalPlayer self = MiscUtil.cast(this);
        if (SpectralMovement.isMovementActive(self)) {
            ci.cancel();
        }
    }

    @Inject(method = "suffocatesAt", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoClientSuffocate(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer self = MiscUtil.cast(this);
        if (SpectralMovement.isMovementActive(self)) {
            cir.setReturnValue(false);
        }
    }
}
