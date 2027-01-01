package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = DynamismGemModifierHelper.class, remap = false)
public abstract class MixinDynamismGemModifierHelper {

    @Inject(method = "rollGem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/util/RandomSource;)Z",
            at = @At("RETURN"))
    private static void astraladdon$rollSlots(ItemStack gem, RandomSource random, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ()) {
            BladeAttunementPerks.rollGem(gem);
        }
    }
}
