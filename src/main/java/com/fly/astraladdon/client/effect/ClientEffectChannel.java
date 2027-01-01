package com.fly.astraladdon.client.effect;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;

public interface ClientEffectChannel {

    @FunctionalInterface
    interface TickHandler {

        void tick(ClientLevel level, long gameTime);
    }

    @FunctionalInterface
    interface RenderHandler {

        void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                    ClientLevel level, float partialTick, long gameTime);
    }

    default void tick(ClientLevel level, long gameTime) {
    }

    default void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                        ClientLevel level, float partialTick, long gameTime) {
    }

    default void clear() {
    }

    static ClientEffectChannel of(@Nullable TickHandler tick, @Nullable RenderHandler render, @Nullable Runnable clear) {
        return new ClientEffectChannel() {
            @Override
            public void tick(ClientLevel level, long gameTime) {
                if (tick != null) {
                    tick.tick(level, gameTime);
                }
            }

            @Override
            public void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                               ClientLevel level, float partialTick, long gameTime) {
                if (render != null) {
                    render.render(buffers, event, level, partialTick, gameTime);
                }
            }

            @Override
            public void clear() {
                if (clear != null) {
                    clear.run();
                }
            }
        };
    }
}
