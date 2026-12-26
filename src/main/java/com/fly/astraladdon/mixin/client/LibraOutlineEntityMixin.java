package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.LibraEffects;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class LibraOutlineEntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void astraladdon$tintLibraLinkedTargets(CallbackInfoReturnable<Integer> callback) {
        Entity self = (Entity) (Object) this;
        if (LibraEffects.isLinkedEntity(self)) {
            callback.setReturnValue(LibraEffects.linkedOutlineColor(self));
        }
    }
}
