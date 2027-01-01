package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.LibraCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record LibraCastPacket(int targetId) implements CustomPacketPayload {

    private static final Type<LibraCastPacket> TYPE = new Type<>(AstralAddon.key("libra_cast"));
    private static final StreamCodec<RegistryFriendlyByteBuf, LibraCastPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LibraCastPacket::targetId,
            LibraCastPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                LibraCombat.castSingle(player, packet.targetId());
            }
        });
    }

    @Override
    public Type<LibraCastPacket> type() {
        return TYPE;
    }
}
