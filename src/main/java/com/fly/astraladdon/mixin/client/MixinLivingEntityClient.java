package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityClient {

    @WrapWithCondition(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;makePoofParticles()V"))
    private boolean astraladdon$showDeathPoof(LivingEntity entity) {
        return !DeathConstellationEffects.replacesDeathPoof(entity);
    }
}
