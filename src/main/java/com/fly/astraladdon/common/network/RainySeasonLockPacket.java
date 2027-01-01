package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record RainySeasonLockPacket(int targetId) implements CustomPacketPayload {

    private static final Type<RainySeasonLockPacket> TYPE = new Type<>(AstralAddon.key("rainy_season_lock"));
    private static final StreamCodec<RegistryFriendlyByteBuf, RainySeasonLockPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RainySeasonLockPacket::targetId,
            RainySeasonLockPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                RainySeasonCombat.updateLock(player, packet.targetId());
            }
        });
    }

    @Override
    public Type<RainySeasonLockPacket> type() {
        return TYPE;
    }
}
