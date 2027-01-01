package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record BladeRecallPacket(boolean held) implements CustomPacketPayload {

    private static final Type<BladeRecallPacket> TYPE = new Type<>(AstralAddon.key("blade_recall"));
    private static final StreamCodec<RegistryFriendlyByteBuf, BladeRecallPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BladeRecallPacket::held, BladeRecallPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer owner) {
                AstralBladeHandler.updateRecallInput(owner, packet.held());
            }
        });
    }

    @Override
    public Type<BladeRecallPacket> type() {
        return TYPE;
    }
}
