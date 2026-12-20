package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.render.AstralShellGlint;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Replaces vanilla's purple armor glint with Astral Shell's starlight glint on worn real armor
 * (both enchanted and unenchanted) while the player wears the Astral Shell curio.
 */
@Mixin(HumanoidArmorLayer.class)
abstract class AstralShellArmorGlintMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> {
    @WrapOperation(
            method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hasFoil()Z"))
    private boolean astraladdon$enableStarlightArmorGlint(ItemStack stack, Operation<Boolean> original,
                                                          PoseStack poseStack, MultiBufferSource buffers,
                                                          T entity, EquipmentSlot slot, int packedLight, A model,
                                                          float limbSwing, float limbSwingAmount, float partialTick,
                                                          float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity instanceof Player player && AstralShellHandler.hasActiveArmor(player)) {
            return true;
        }
        return original.call(stack);
    }

    @WrapOperation(
            method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderGlint(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;)V"))
    private void astraladdon$renderStarlightArmorGlint(HumanoidArmorLayer<T, M, A> instance,
                                                       PoseStack poseStack, MultiBufferSource buffers,
                                                       int packedLight, Model armorModel,
                                                       Operation<Void> original,
                                                       PoseStack pStack, MultiBufferSource pBuffers,
                                                       T entity, EquipmentSlot slot, int pLight, A baseModel,
                                                       float limbSwing, float limbSwingAmount, float partialTick,
                                                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity instanceof Player player && AstralShellHandler.hasActiveArmor(player)) {
            armorModel.renderToBuffer(poseStack, buffers.getBuffer(AstralShellGlint.ARMOR_GLINT),
                    packedLight, OverlayTexture.NO_OVERLAY);
            return;
        }
        original.call(instance, poseStack, buffers, packedLight, armorModel);
    }
}
