package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class StellarDeathProtectionMixin {
    @Inject(method = "hurt", at = @At("HEAD"))
    private void astraladdon$rememberHealth(DamageSource source, float damage, CallbackInfoReturnable<Boolean> callback,
                                            @Share("healthBefore") LocalFloatRef healthBefore) {
        if ((Object) this instanceof ServerPlayer player) {
            healthBefore.set(player.getHealth());
        }
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;checkTotemDeathProtection(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean astraladdon$protectWithBottledStars(LivingEntity entity, DamageSource source, Operation<Boolean> original,
                                                      @Share("healthBefore") LocalFloatRef healthBefore) {
        return original.call(entity, source) || entity instanceof ServerPlayer player
                && BottledStarsHandler.rescue(player, source, healthBefore.get());
    }
}
