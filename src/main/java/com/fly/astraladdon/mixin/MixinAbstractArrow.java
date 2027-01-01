package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractArrow.class)
public abstract class MixinAbstractArrow {

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean astraladdon$showVanillaFlightParticles(Level level, ParticleOptions particle,
                                                           double x, double y, double z, double dx, double dy, double dz) {
        AbstractArrow self = MiscUtil.cast(this);
        return !(self instanceof StarlightArrowProjectile);
    }
}
