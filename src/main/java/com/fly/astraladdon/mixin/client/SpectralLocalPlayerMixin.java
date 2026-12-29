package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.common.spectral.SpectralMovement;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents vanilla {@link LocalPlayer#moveTowardsClosestSpace} from violently pushing a Spectral
 * player back out of phaseable ≤ 4-block walls on the client.
 */
@Mixin(LocalPlayer.class)
abstract class SpectralLocalPlayerMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralSkipWallPushOut(double x, double z, CallbackInfo ci) {
        if (SpectralMovement.isMovementActive((LocalPlayer) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "suffocatesAt", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoClientSuffocate(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (SpectralMovement.isMovementActive((LocalPlayer) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
