package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralMovement;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents vanilla {@link Player#updatePlayerPose()} from forcing crawl/swimming pose when a
 * Spectral player walks under a 1-block overhang or micro-phases through a ≤ 4-block obstacle.
 */
@Mixin(Player.class)
abstract class SpectralPlayerMixin {
    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralKeepStandingPose(Pose pose, CallbackInfoReturnable<Boolean> cir) {
        if ((pose == Pose.STANDING || pose == Pose.CROUCHING || pose == Pose.SWIMMING)
                && SpectralMovement.canStandWhilePhasing((Player) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
