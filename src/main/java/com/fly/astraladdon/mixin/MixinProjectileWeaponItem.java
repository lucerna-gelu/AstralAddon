package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.event.handler.NightHunterCrownHandler;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ProjectileWeaponItem.class)
public abstract class MixinProjectileWeaponItem {

    @Inject(method = "draw", at = @At("RETURN"), cancellable = true)
    private static void astraladdon$payForStarlightArrow(ItemStack weapon, ItemStack ammo, LivingEntity shooter,
                                                         CallbackInfoReturnable<List<ItemStack>> result) {
        if (!result.getReturnValue().isEmpty() && result.getReturnValue().getFirst().is(ItemsAA.STARLIGHT_ARROW)
                && !NightHunterCrownHandler.payForDraw(shooter, weapon)) {
            result.setReturnValue(List.of());
        }
    }
}
