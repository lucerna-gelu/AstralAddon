package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.LucernaLight;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    @ModifyReturnValue(method = "getPackedLightCoords", at = @At("RETURN"))
    private int astraladdon$lightEntities(int packed, Entity entity, float partialTick) {
        if (!LucernaLight.hasLights()) return packed;
        return LucernaLight.apply(packed, BlockPos.containing(entity.getLightProbePosition(partialTick)));
    }
}
