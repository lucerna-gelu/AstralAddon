package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralAuthority;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
public abstract class MixinProjectile {

    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralProjectilePassThrough(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof Player player && SpectralAuthority.has(player)) {
            Projectile self = MiscUtil.cast(this);
            if (self.getOwner() != player) {
                SpectralAuthority.onProjectilePassThrough(self, player);
                cir.setReturnValue(false);
            }
        }
    }
}
