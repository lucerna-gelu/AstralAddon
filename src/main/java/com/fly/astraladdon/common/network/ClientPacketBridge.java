package com.fly.astraladdon.common.network;

import javax.annotation.Nullable;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

// Dist-safe dispatch bridge populated by ClientProxy so common code never loads client classes on dedicated servers.
public class ClientPacketBridge {

    @Nullable
    private static volatile Consumer<SoundAAPlayPacket> soundPlayHandler;
    @Nullable
    private static volatile Consumer<DimmedStarEffectPacket> dimmedStarEffectHandler;
    @Nullable
    private static volatile Consumer<GuidingStarFeedbackPacket> guidingStarFeedbackHandler;
    @Nullable
    private static volatile LongSupplier clientGameTimeSupplier;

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
        if (handler != null) {
            handler.accept(packet);
        }
    }

    public static void handleDimmedStarEffect(DimmedStarEffectPacket packet) {
        Consumer<DimmedStarEffectPacket> handler = dimmedStarEffectHandler;
        if (handler != null) {
            handler.accept(packet);
        }
    }

    public static void handleGuidingStarFeedback(GuidingStarFeedbackPacket packet) {
        Consumer<GuidingStarFeedbackPacket> handler = guidingStarFeedbackHandler;
        if (handler != null) {
            handler.accept(packet);
        }
    }

    public static long clientGameTime(long fallback) {
        LongSupplier supplier = clientGameTimeSupplier;
        if (supplier == null) return fallback;
        long value = supplier.getAsLong();
        return value >= 0L ? value : fallback;
    }
}
