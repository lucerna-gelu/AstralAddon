package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import hellfirepvp.astralsorcery.common.util.time.TimeStopEffectHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TimeStopEffectHelper.class, remap = false)
public abstract class MixinTimeStopEffectHelper {

    @Inject(method = "playEntityTickParticles", at = @At("HEAD"), cancellable = true)
    private static void astraladdon$recolorBladeTimeStop(Entity entity, RandomSource random, CallbackInfo callback) {
        if (BladeClientMarks.hasBladeTimeStop(entity)) {
            BladeEffects.timeStopParticle(entity, random);
            callback.cancel();
        }
    }
}
