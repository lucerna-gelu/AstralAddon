package com.fly.astraladdon.common.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Centralized payload registration for all Astral Addon C2S and S2C packets.
 */
public final class NetworkRegistryAA {
    private NetworkRegistryAA() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        BladeRecallPacket.register(event);
        RadiancePrismShot.register(event);
        RainySeasonLockPacket.register(event);
        RainySeasonRainPacket.register(event);
        NightHunterAimPacket.register(event);
        LibraCastPacket.register(event);
        GuidingStarSyncPacket.register(event);
        GuidingStarActionPacket.register(event);
        SovereignPacket.register(event);
        SpectralPacket.register(event);
        GuidingStarFeedbackPacket.register(event);
        DimmedStarEffectPacket.register(event);
        SoundAAPlayPacket.register(event);
    }
}
