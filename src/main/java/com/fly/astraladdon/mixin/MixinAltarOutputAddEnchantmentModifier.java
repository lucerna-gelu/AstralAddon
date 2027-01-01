package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarCraftingInput;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputAddEnchantmentModifier;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AltarOutputAddEnchantmentModifier.class, remap = false)
public abstract class MixinAltarOutputAddEnchantmentModifier {

    @Inject(method = "modifyOutput", at = @At("RETURN"))
    private void astraladdon$rollSlot(ItemStack output, AltarCraftingInput input, HolderLookup.Provider registries,
                                     CallbackInfoReturnable<ItemStack> result) {
        if (result.getReturnValue().is(ItemsAS.ENCHANTMENT_AMULET) && input.getAltar() != null
                && input.getAltar().getLevel() instanceof ServerLevel level) {
            BladeAttunementPerks.rollPrism(result.getReturnValue(), level.getRandom());
        }
    }
}
