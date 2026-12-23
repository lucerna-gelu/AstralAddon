package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
abstract class StarblessedFoodDataMixin {
    @Shadow
    private int foodLevel;

    @Inject(method = "tick", at = @At("TAIL"))
    private void astraladdon$keepSatietyFull(Player player, CallbackInfo ci) {
        if (this.foodLevel < 20 && StarblessedAnkhItem.isActive(player)) {
            this.foodLevel = 20;
        }
    }
}
