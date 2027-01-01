package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import com.fly.astraladdon.client.effect.LucernaLight;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer {

    @Inject(method = "renderEntity", at = @At("HEAD"), cancellable = true)
    private void astraladdon$hideCapturedBody(Entity entity, double camX, double camY, double camZ,
                                              float partialTick, PoseStack poses, MultiBufferSource buffers,
                                              CallbackInfo callback) {
        if (DeathConstellationEffects.hideModel(entity)) {
            callback.cancel();
        }
    }

    @ModifyReturnValue(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"))
    private static int astraladdon$lightBlocks(int packed, BlockAndTintGetter level, BlockState state, BlockPos pos) {
        return LucernaLight.apply(packed, pos);
    }

    @ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
    private float astraladdon$dimStars(float brightness) {
        return StellarManaSky.background(brightness);
    }
}
