package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows the server's movement validator to accept legitimate Spectral micro-phasing moves through
 * ≤ 4-block obstacles without rubberbanding, and prevents false anti-fly kicks while walking over
 * ravines or End void on Ghost Footing.
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SpectralServerMovementMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "isPlayerCollidingWithAnythingNew", at = @At("HEAD"), cancellable = true)
    private void astraladdon$allowSpectralPhaseMove(LevelReader level, AABB box,
                                                    double x, double y, double z,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (SpectralMovement.isMoveTargetPhaseable(this.player, x, y, z)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "noBlocksAround", at = @At("HEAD"), cancellable = true)
    private void astraladdon$allowSpectralGhostFooting(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity == this.player && SpectralMovement.isGhostFootingNow(this.player)) {
            cir.setReturnValue(false);
        }
    }
}
