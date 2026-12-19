package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.render.StellarManaSky;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.client.sky.AstralSkyRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class StellarBackgroundMixin {
    @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
    private float astraladdon$dimStars(float brightness) {
        return StellarManaSky.background(brightness);
    }
}

@Mixin(value = AstralSkyRenderer.class, remap = false)
abstract class AstralStellarBackgroundMixin {
    @ModifyExpressionValue(method = "renderStars", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
    private float astraladdon$dimStars(float brightness) {
        return StellarManaSky.background(brightness);
    }
}
