package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class DeathConstellationLevelRendererMixin {
    @Inject(method = "renderEntity", at = @At("HEAD"), cancellable = true)
    private void astraladdon$hideCapturedBody(Entity entity, double camX, double camY, double camZ,
                                              float partialTick, PoseStack poses, MultiBufferSource buffers,
                                              CallbackInfo callback) {
        if (DeathConstellationEffects.hideModel(entity)) callback.cancel();
    }
}
