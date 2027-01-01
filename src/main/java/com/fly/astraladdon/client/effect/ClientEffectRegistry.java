package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

public class ClientEffectRegistry {

    private static final List<ClientEffectChannel> CHANNELS = new ArrayList<>();
    private static final List<Runnable> RESETS = new ArrayList<>();

    private static ClientLevel activeLevel;
    private static boolean installed;

    public static void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(ClientEffectRegistry::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientEffectRegistry::onRenderLevel);
    }

    public static void register(ClientEffectChannel channel) {
        if (!CHANNELS.contains(channel)) {
            CHANNELS.add(channel);
        }
    }

    public static void registerReset(Runnable reset) {
        if (!RESETS.contains(reset)) {
            RESETS.add(reset);
        }
    }

    public static void clearAll() {
        activeLevel = null;
        for (ClientEffectChannel channel : CHANNELS) {
            try {
                channel.clear();
            } catch (Throwable throwable) {
                AstralAddon.LOG.error("Failed to clear client effect channel {}", channel.getClass().getSimpleName(), throwable);
            }
        }
        for (Runnable reset : RESETS) {
            try {
                reset.run();
            } catch (Throwable throwable) {
                AstralAddon.LOG.error("Failed to run client reset callback", throwable);
            }
        }
    }

    private static void syncLevel(ClientLevel level) {
        if (activeLevel != level) {
            clearAll();
            activeLevel = level;
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        syncLevel(client.level);
        if (activeLevel == null || client.isPaused()) return;
        long gameTime = activeLevel.getGameTime();
        for (ClientEffectChannel channel : CHANNELS) {
            try {
                channel.tick(activeLevel, gameTime);
            } catch (Throwable throwable) {
                AstralAddon.LOG.error("Failed to tick client effect channel {}", channel.getClass().getSimpleName(), throwable);
            }
        }
    }

    private static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft client = Minecraft.getInstance();
        syncLevel(client.level);
        if (activeLevel == null) return;
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long gameTime = activeLevel.getGameTime();
        for (ClientEffectChannel channel : CHANNELS) {
            try {
                channel.render(buffers, event, activeLevel, partialTick, gameTime);
            } catch (Throwable throwable) {
                AstralAddon.LOG.error("Failed to render client effect channel {}", channel.getClass().getSimpleName(), throwable);
            }
        }
    }
}
