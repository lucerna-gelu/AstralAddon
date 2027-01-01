package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
public abstract class MixinLivingEntityRenderer {

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void astraladdon$captureBody(EntityModel<?> model, PoseStack poses, VertexConsumer vertices,
                                         int light, int overlay, int color, Operation<Void> original, LivingEntity entity) {
        DeathConstellationEffects.SurfaceCapture capture = DeathConstellationEffects.beginCapture(entity);
        if (capture == null) {
            original.call(model, poses, vertices, light, overlay, color);
            return;
        }
        original.call(model, poses, VertexMultiConsumer.create(vertices, capture), light, overlay, color);
        capture.finish();
    }
}
