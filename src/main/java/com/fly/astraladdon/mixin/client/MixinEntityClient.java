package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.effect.LibraEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class MixinEntityClient {

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void astraladdon$tintHighlightedTargets(CallbackInfoReturnable<Integer> callback) {
        Entity self = MiscUtil.cast(this);
        if (BladeClientMarks.isChainTarget(self)) {
            callback.setReturnValue(BladeEffects.rgb(BladeAttunement.BOOTES));
        } else if (LibraEffects.isLinkedEntity(self)) {
            callback.setReturnValue(LibraEffects.linkedOutlineColor(self));
        }
    }
}
