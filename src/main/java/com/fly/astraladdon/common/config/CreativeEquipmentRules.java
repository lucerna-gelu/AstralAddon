package com.fly.astraladdon.common.config;

import com.fly.astraladdon.common.lib.AttachmentsAA;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public final class CreativeEquipmentRules {
    private CreativeEquipmentRules() {}

    public static boolean requirementsEnabled(MinecraftServer server) {
        return server.overworld().getExistingData(AttachmentsAA.CREATIVE_EQUIPMENT_REQUIREMENTS).orElse(false);
    }

    public static void setRequirementsEnabled(MinecraftServer server, boolean required) {
        server.overworld().setData(AttachmentsAA.CREATIVE_EQUIPMENT_REQUIREMENTS, required);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            syncPlayer(player);
        }
    }

    public static boolean requiresCosts(Player player) {
        return player.isCreative() && (player instanceof ServerPlayer serverPlayer
                ? requirementsEnabled(serverPlayer.serverLevel().getServer())
                : player.getExistingData(AttachmentsAA.CREATIVE_EQUIPMENT_REQUIREMENTS).orElse(false));
    }

    public static boolean bypassesCosts(Player player) {
        return player.isCreative() && !requiresCosts(player);
    }

    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) syncPlayer(player);
    }

    private static void syncPlayer(ServerPlayer player) {
        boolean required = requirementsEnabled(player.serverLevel().getServer());
        player.setData(AttachmentsAA.CREATIVE_EQUIPMENT_REQUIREMENTS, required);
    }
}
