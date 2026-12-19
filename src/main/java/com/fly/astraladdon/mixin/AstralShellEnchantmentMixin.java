package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import hellfirepvp.astralsorcery.common.event.helper.EnchantmentModifierHelper;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Predicate;

/**
 * Doubles worn armor enchantment levels inside Astral Sorcery's dynamic enchantment pipeline so
 * both gameplay effects (GetEnchantmentLevelEvent) and tooltips match the Resplendent Prism.
 */
@Mixin(value = EnchantmentModifierHelper.class, remap = false)
abstract class AstralShellEnchantmentMixin {
    @Inject(method = "addEnchantments(Lnet/minecraft/world/item/enchantment/ItemEnchantments$Mutable;Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Predicate;)V",
            at = @At("HEAD"))
    private static void astraladdon$doubleArmorEnchantments(ItemEnchantments.Mutable enchants, ItemStack hostStack,
                                                            Predicate<Holder<Enchantment>> filter, CallbackInfo ci) {
        AstralShellHandler.doubleArmorEnchantments(enchants, hostStack, filter);
    }
}
