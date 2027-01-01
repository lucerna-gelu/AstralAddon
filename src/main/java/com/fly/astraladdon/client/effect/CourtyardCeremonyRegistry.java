package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CourtyardCeremonyRegistry {

    private static final Map<ResourceLocation, CourtyardCeremonyClient> CEREMONIES = new ConcurrentHashMap<>();

    static {
        register(CoronationEffects.CLIENT);
    }

    public static void register(CourtyardCeremonyClient ceremony) {
        CEREMONIES.put(ceremony.getId(), ceremony);
    }

    @Nullable
    public static CourtyardCeremonyClient get(@Nullable ResourceLocation id) {
        return id == null ? null : CEREMONIES.get(id);
    }

    @Nullable
    public static CourtyardCeremonyClient activeFor(@Nullable ClientSession session) {
        if (session == null) return null;
        if (session.ceremonyId != null) {
            return CEREMONIES.get(session.ceremonyId);
        }
        for (CourtyardCeremonyClient ceremony : CEREMONIES.values()) {
            if (ceremony.handlesSession(session)) {
                return ceremony;
            }
        }
        return null;
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        for (CourtyardCeremonyClient ceremony : CEREMONIES.values()) {
            ceremony.registerRenderBuffers(event);
        }
    }

    public static void tick(@Nullable ClientSession localSession, long now) {
        CourtyardCeremonyClient active = activeFor(localSession);
        for (CourtyardCeremonyClient ceremony : CEREMONIES.values()) {
            if (ceremony == active) {
                ceremony.tick(localSession, now);
            } else {
                ceremony.stop();
            }
        }
    }

    public static void stopAll() {
        for (CourtyardCeremonyClient ceremony : CEREMONIES.values()) {
            ceremony.stop();
        }
    }

    public static boolean shouldHideLocalPlayer(Player player) {
        for (CourtyardCeremonyClient ceremony : CEREMONIES.values()) {
            if (ceremony.shouldHideLocalPlayer(player)) {
                return true;
            }
        }
        return false;
    }

    public static boolean suppressesStandardRewardDescent(ClientSession session) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null && ceremony.suppressesStandardRewardDescent(session);
    }

    public static float skyPulse(ClientSession session, long now, float partial) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.skyPulse(session, now, partial) : 0F;
    }

    public static int pillarStarColor(ClientSession session, int pillarIdx, int baseRgb, long now, float partial) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.pillarStarColor(session, pillarIdx, baseRgb, now, partial) : baseRgb;
    }

    public static double pillarStarRadius(ClientSession session, int pillarIdx, double baseRadius, long now, float partial) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.pillarStarRadius(session, pillarIdx, baseRadius, now, partial) : baseRadius;
    }

    public static float pillarStarFlare(ClientSession session, int pillarIdx, float baseFlare, long now, float partial) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.pillarStarFlare(session, pillarIdx, baseFlare, now, partial) : baseFlare;
    }

    public static void drawSky(MultiBufferSource.BufferSource buffers, ClientSession session,
                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                               long now, float partial, float visibility) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        if (ceremony != null) {
            ceremony.drawSky(buffers, session, camPos, camRight, camUp, now, partial, visibility);
        }
    }

    public static void drawAdditive(VertexConsumer ribbons, VertexConsumer stars, ClientSession session,
                                    Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                    float visibility, float time, long now, float partial) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        if (ceremony != null) {
            ceremony.drawAdditive(ribbons, stars, session, camPos, camRight, camUp, visibility, time, now, partial);
        }
    }

    public static void drawPostBatch(MultiBufferSource.BufferSource buffers, ClientSession session,
                                     Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                     long now, float partial, float visibility) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        if (ceremony != null) {
            ceremony.drawPostBatch(buffers, session, camPos, camRight, camUp, now, partial, visibility);
        }
    }

    @Nullable
    public static String waitWhisperHintKey(ClientSession session) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.waitWhisperHintKey(session) : null;
    }

    public static float wishWhisperFadeOut(ClientSession session, float age) {
        CourtyardCeremonyClient ceremony = activeFor(session);
        return ceremony != null ? ceremony.wishWhisperFadeOut(session, age) : -1F;
    }
}
