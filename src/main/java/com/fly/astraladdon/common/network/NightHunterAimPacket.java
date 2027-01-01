package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.NightHunterCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record NightHunterAimPacket(InteractionHand hand, NightHunterCombat.Mode mode, int targetId)
        implements CustomPacketPayload {

    private static final Type<NightHunterAimPacket> TYPE = new Type<>(AstralAddon.key("night_hunter_aim"));
    private static final StreamCodec<RegistryFriendlyByteBuf, NightHunterAimPacket> CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(InteractionHand.class), NightHunterAimPacket::hand,
            NeoForgeStreamCodecs.enumCodec(NightHunterCombat.Mode.class), NightHunterAimPacket::mode,
            ByteBufCodecs.VAR_INT, NightHunterAimPacket::targetId,
            NightHunterAimPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                NightHunterCombat.updateAim(player, packet.hand(), packet.mode(), packet.targetId());
            }
        });
    }

    @Override
    public Type<NightHunterAimPacket> type() {
        return TYPE;
    }
}
