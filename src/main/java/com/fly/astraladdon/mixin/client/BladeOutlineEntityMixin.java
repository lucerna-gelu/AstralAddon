package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class BladeOutlineEntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void astraladdon$tintBladeTargets(CallbackInfoReturnable<Integer> callback) {
        if (BladeClientMarks.isChainTarget((Entity) (Object) this)) {
            callback.setReturnValue(BladeEffects.rgb(BladeAttunement.BOOTES));
        }
    }
}
