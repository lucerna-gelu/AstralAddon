package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.LibraEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void astraladdon$showHighlightedTargets(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        if (BladeClientMarks.isChainTarget(entity) || LibraEffects.isLinkedEntity(entity)) {
            callback.setReturnValue(true);
        }
    }
}
