package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.util.tick.TimeoutList;
import hellfirepvp.astralsorcery.common.util.time.TimeStopController;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TimeStopController.class, remap = false)
public interface TimeStopControllerAccessor {

    @Accessor("freezeTimeout")
    static TimeoutList<LivingEntity> astraladdon$getFreezeTimeout() {
        throw new AssertionError();
    }
}
