package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import hellfirepvp.astralsorcery.common.item.EnchantmentAmuletItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EnchantmentAmuletItem.class, remap = false)
public abstract class MixinEnchantmentAmuletItem {

    @Inject(method = "inventoryTick", at = @At("TAIL"))
    private void astraladdon$rollSlot(ItemStack stack, Level level, Entity entity, int slot, boolean selected, CallbackInfo ci) {
        if (level instanceof ServerLevel) {
            BladeAttunementPerks.rollPrism(stack, level.getRandom());
        }
    }
}
