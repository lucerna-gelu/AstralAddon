package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.util.time.TimeStopController;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = TimeStopController.class, remap = false)
public abstract class MixinTimeStopController {

    @ModifyArgs(method = "freeze", at = @At(value = "INVOKE",
            target = "Lhellfirepvp/astralsorcery/common/util/tick/TimeoutList;setOrAddTimeout(ILjava/lang/Object;)Z"))
    private static void astraladdon$preserveLongerFreeze(Args args) {
        LivingEntity entity = args.get(1);
        int duration = args.get(0);
        int remaining = AccessorTimeStopController.astraladdon$getFreezeTimeout().getTimeout(entity);
        args.set(0, Math.max(duration, remaining));
    }
}
