package com.fly.astraladdon.common.network;

import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Dist-safe dispatch bridge so common networking & ritual classes never import or load client classes
 * on dedicated servers. Populated once by {@code ClientProxy} on the client dist.
 */
public final class ClientPacketBridge {
    @Nullable
    private static volatile Consumer<SoundAAPlayPacket> soundPlayHandler;
    @Nullable
    private static volatile Consumer<DimmedStarEffectPacket> dimmedStarEffectHandler;
    @Nullable
    private static volatile Consumer<GuidingStarFeedbackPacket> guidingStarFeedbackHandler;
    @Nullable
    private static volatile LongSupplier clientGameTimeSupplier;

    private ClientPacketBridge() {}

    public static void register(
            Consumer<SoundAAPlayPacket> soundPlay,
            Consumer<DimmedStarEffectPacket> dimmedStarEffect,
            Consumer<GuidingStarFeedbackPacket> guidingStarFeedback,
            LongSupplier clientGameTime) {
        soundPlayHandler = soundPlay;
        dimmedStarEffectHandler = dimmedStarEffect;
        guidingStarFeedbackHandler = guidingStarFeedback;
        clientGameTimeSupplier = clientGameTime;
    }

    public static void handleSoundPlay(SoundAAPlayPacket packet) {
        Consumer<SoundAAPlayPacket> handler = soundPlayHandler;
        if (handler != null) handler.accept(packet);
    }

    public static void handleDimmedStarEffect(DimmedStarEffectPacket packet) {
        Consumer<DimmedStarEffectPacket> handler = dimmedStarEffectHandler;
        if (handler != null) handler.accept(packet);
    }

    public static void handleGuidingStarFeedback(GuidingStarFeedbackPacket packet) {
        Consumer<GuidingStarFeedbackPacket> handler = guidingStarFeedbackHandler;
        if (handler != null) handler.accept(packet);
    }

    public static long clientGameTime(long fallback) {
        LongSupplier supplier = clientGameTimeSupplier;
        if (supplier == null) return fallback;
        long value = supplier.getAsLong();
        return value >= 0L ? value : fallback;
    }
}
