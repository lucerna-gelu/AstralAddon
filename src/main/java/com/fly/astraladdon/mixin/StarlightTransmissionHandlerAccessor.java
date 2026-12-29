package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.starlight.api.TransmissionSourceNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionChain;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Read-only accessor into Astral Sorcery's active Starlight Transmission Chains so the
 * Stage-2 Dimmed Star can detect simultaneous Focus Crystal beams from the 5 Bright Constellations.
 */
@Mixin(value = StarlightTransmissionLevelHandler.class, remap = false)
public interface StarlightTransmissionHandlerAccessor {
    @Accessor("sourceChains")
    Map<TransmissionSourceNode, StarlightTransmissionChain> astraladdon$getSourceChains();
}
