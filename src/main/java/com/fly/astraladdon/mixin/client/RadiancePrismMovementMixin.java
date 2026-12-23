package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.event.handler.RadiancePrismInputHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class RadiancePrismMovementMixin {
    @ModifyExpressionValue(method = {"aiStep", "canStartSprinting"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean astraladdon$allowPrismMovement(boolean usingItem) {
        return usingItem && !RadiancePrismInputHandler.channeling((LocalPlayer) (Object) this);
    }
}
