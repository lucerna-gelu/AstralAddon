package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.render.AstralShellGlint;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces vanilla's purple enchantment foil with Astral Shell's flowing starlight glint on
 * blessed armor and held damageable items (both enchanted and unenchanted).
 */
@Mixin(ItemRenderer.class)
abstract class AstralShellItemGlintMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer astraladdon$overrideFoilBuffer(MultiBufferSource buffers, RenderType renderType,
                                                          boolean isItem, boolean hasFoil,
                                                          Operation<VertexConsumer> original,
                                                          ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                                          PoseStack poseStack, MultiBufferSource renderBuffers,
                                                          int packedLight, int packedOverlay, BakedModel model) {
        if (AstralShellGlint.isBlessedForRender(stack)) {
            return AstralShellGlint.wrapFoil(buffers, renderType, true);
        }
        return original.call(buffers, renderType, isItem, hasFoil);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getFoilBufferDirect(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer astraladdon$overrideDirectFoilBuffer(MultiBufferSource buffers, RenderType renderType,
                                                                boolean isItem, boolean hasFoil,
                                                                Operation<VertexConsumer> original,
                                                                ItemStack stack, ItemDisplayContext context, boolean leftHand,
                                                                PoseStack poseStack, MultiBufferSource renderBuffers,
                                                                int packedLight, int packedOverlay, BakedModel model) {
        if (AstralShellGlint.isBlessedForRender(stack)) {
            return AstralShellGlint.wrapFoil(buffers, renderType, true);
        }
        return original.call(buffers, renderType, isItem, hasFoil);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/BlockEntityWithoutLevelRenderer;renderByItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V"))
    private void astraladdon$trackCustomItemGlint(BlockEntityWithoutLevelRenderer renderer, ItemStack stack,
                                                  ItemDisplayContext context, PoseStack poseStack,
                                                  MultiBufferSource buffers, int packedLight, int packedOverlay,
                                                  Operation<Void> original) {
        boolean blessed = AstralShellGlint.isBlessedForRender(stack);
        boolean previous = AstralShellGlint.isCustomItemBlessed();
        if (blessed == previous) {
            original.call(renderer, stack, context, poseStack, buffers, packedLight, packedOverlay);
            return;
        }
        AstralShellGlint.setCustomItemBlessed(blessed);
        try {
            original.call(renderer, stack, context, poseStack, buffers, packedLight, packedOverlay);
        } finally {
            AstralShellGlint.setCustomItemBlessed(previous);
        }
    }

    @Inject(method = "getFoilBufferDirect", at = @At("HEAD"), cancellable = true)
    private static void astraladdon$overrideBewlrGlint(MultiBufferSource buffers, RenderType renderType,
                                                       boolean isItem, boolean hasFoil,
                                                       CallbackInfoReturnable<VertexConsumer> cir) {
        if (AstralShellGlint.isCustomItemBlessed()) {
            cir.setReturnValue(AstralShellGlint.wrapFoil(buffers, renderType, isItem));
        }
    }
}
