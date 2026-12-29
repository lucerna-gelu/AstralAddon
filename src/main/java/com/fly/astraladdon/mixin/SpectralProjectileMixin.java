package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralAuthority;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows non-owner / hostile projectiles to pass straight through a Spectral player's phantom body
 * without hitting, sticking, or detonating on them.
 */
@Mixin(Projectile.class)
abstract class SpectralProjectileMixin {
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralProjectilePassThrough(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof Player player && SpectralAuthority.has(player)) {
            Projectile self = (Projectile) (Object) this;
            if (self.getOwner() != player) {
                SpectralAuthority.onProjectilePassThrough(self, player);
                cir.setReturnValue(false);
            }
        }
    }
}
