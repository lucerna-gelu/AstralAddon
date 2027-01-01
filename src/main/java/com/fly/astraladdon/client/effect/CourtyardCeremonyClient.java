package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import javax.annotation.Nullable;

public interface CourtyardCeremonyClient {

    ResourceLocation getId();

    default boolean handlesSession(ClientSession session) {
        return this.getId().equals(session.ceremonyId);
    }

    default void registerRenderBuffers(RegisterRenderBuffersEvent event) {
    }

    default void tick(@Nullable ClientSession session, long now) {
    }

    default void stop() {
    }

    default boolean shouldHideLocalPlayer(Player player) {
        return false;
    }

    default boolean suppressesStandardRewardDescent(ClientSession session) {
        return this.getId().equals(session.ceremonyId);
    }

    default float skyPulse(ClientSession session, long now, float partial) {
        return 0F;
    }

    default int pillarStarColor(ClientSession session, int pillarIdx, int baseRgb, long now, float partial) {
        return baseRgb;
    }

    default double pillarStarRadius(ClientSession session, int pillarIdx, double baseRadius, long now, float partial) {
        return baseRadius;
    }

    default float pillarStarFlare(ClientSession session, int pillarIdx, float baseFlare, long now, float partial) {
        return baseFlare;
    }

    default void drawSky(MultiBufferSource.BufferSource buffers, ClientSession session,
                         Vec3 camPos, Vec3 camRight, Vec3 camUp,
                         long now, float partial, float visibility) {
    }

    default void drawAdditive(VertexConsumer ribbons, VertexConsumer stars, ClientSession session,
                              Vec3 camPos, Vec3 camRight, Vec3 camUp,
                              float visibility, float time, long now, float partial) {
    }

    default void drawPostBatch(MultiBufferSource.BufferSource buffers, ClientSession session,
                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                               long now, float partial, float visibility) {
    }

    @Nullable
    default String waitWhisperHintKey(ClientSession session) {
        return null;
    }

    default float wishWhisperFadeOut(ClientSession session, float age) {
        return -1F;
    }
}
