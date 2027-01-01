package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import hellfirepvp.astralsorcery.common.visual.type.LumenTransferEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(value = LumenTransferEffect.class, remap = false)
public interface AccessorLumenTransferEffect {

    @Invoker("<init>")
    static LumenTransferEffect astraladdon$create(Lumen lumen, List<Vector3> path) {
        throw new AssertionError();
    }
}
