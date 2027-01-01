package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record RainySeasonRainPacket(boolean active) implements CustomPacketPayload {

    private static final Type<RainySeasonRainPacket> TYPE = new Type<>(AstralAddon.key("rainy_season_rain"));
    private static final StreamCodec<RegistryFriendlyByteBuf, RainySeasonRainPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RainySeasonRainPacket::active,
            RainySeasonRainPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                RainySeasonCombat.setRaining(player, packet.active());
            }
        });
    }

    @Override
    public Type<RainySeasonRainPacket> type() {
        return TYPE;
    }
}
