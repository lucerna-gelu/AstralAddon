package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class StarblessedAnkhMovementMixin {
    @ModifyExpressionValue(method = {"aiStep", "canStartSprinting"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean astraladdon$allowFullSpeedItemUse(boolean usingItem) {
        return usingItem && !StarblessedAnkhItem.isActive((LocalPlayer) (Object) this);
    }

    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUnderWater()Z"))
    private boolean astraladdon$keepSprintInShallowWater(boolean underWater) {
        if (underWater) return true;
        LocalPlayer self = (LocalPlayer) (Object) this;
        return self.isInWater() && StarblessedAnkhItem.isActive(self);
    }

    @ModifyExpressionValue(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;canStartSwimming()Z"))
    private boolean astraladdon$keepSprintInShallowFluid(boolean canStartSwimming) {
        if (canStartSwimming) return true;
        LocalPlayer self = (LocalPlayer) (Object) this;
        return self.isInFluidType((fluidType, height) -> height > 0 && self.canSwimInFluidType(fluidType))
                && StarblessedAnkhItem.isActive(self);
    }
}
