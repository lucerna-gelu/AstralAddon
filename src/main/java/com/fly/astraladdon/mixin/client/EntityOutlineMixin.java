package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.effect.LibraEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Consolidated outline tint hook with explicit priority: Bootes chain targets take precedence over Libra links.
 */
@Mixin(Entity.class)
abstract class EntityOutlineMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void astraladdon$tintHighlightedTargets(CallbackInfoReturnable<Integer> callback) {
        Entity self = (Entity) (Object) this;
        if (BladeClientMarks.isChainTarget(self)) {
            callback.setReturnValue(BladeEffects.rgb(BladeAttunement.BOOTES));
        } else if (LibraEffects.isLinkedEntity(self)) {
            callback.setReturnValue(LibraEffects.linkedOutlineColor(self));
        }
    }
}
