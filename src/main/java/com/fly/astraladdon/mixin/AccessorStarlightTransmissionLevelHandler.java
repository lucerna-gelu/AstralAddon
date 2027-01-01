package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.starlight.api.TransmissionSourceNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionChain;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(value = StarlightTransmissionLevelHandler.class, remap = false)
public interface AccessorStarlightTransmissionLevelHandler {

    @Accessor("sourceChains")
    Map<TransmissionSourceNode, StarlightTransmissionChain> astraladdon$getSourceChains();
}
