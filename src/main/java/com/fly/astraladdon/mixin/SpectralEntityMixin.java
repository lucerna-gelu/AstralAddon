package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralAuthority;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Spectral entity-interaction traits:
 * <ul>
 *   <li>Zero entity push (migrated from Starblessed Ankh).</li>
 *   <li>Zero hard-collider entity blocking (boats, shulkers).</li>
 *   <li>Zero in-wall suffocation while micro-phasing through ≤ 4-block obstacles.</li>
 * </ul>
 */
@Mixin(Entity.class)
abstract class SpectralEntityMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoEntityPush(Entity other, CallbackInfo ci) {
        if (((Object) this instanceof Player self && SpectralAuthority.has(self))
                || (other instanceof Player target && SpectralAuthority.has(target))) {
            ci.cancel();
        }
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralIgnoreHardEntityColliders(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player self && SpectralAuthority.has(self)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoWallSuffocation(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player self && SpectralAuthority.has(self)) {
            cir.setReturnValue(false);
        }
    }
}
