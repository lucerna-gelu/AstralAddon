package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public record SpectralPacket(Set<UUID> grantedPlayers) implements CustomPacketPayload {

    private static final Type<SpectralPacket> TYPE = new Type<>(AstralAddon.key("spectral"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SpectralPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.grantedPlayers.size());
                for (UUID id : packet.grantedPlayers) {
                    buf.writeUUID(id);
                }
            },
            buf -> {
                int count = buf.readVarInt();
                Set<UUID> all = new HashSet<>(count);
                for (int i = 0; i < count; i++) {
                    all.add(buf.readUUID());
                }
                return new SpectralPacket(Set.copyOf(all));
            });

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, ctx) ->
                ctx.enqueueWork(() -> SpectralAuthority.receiveSync(packet)));
    }

    @Override
    public Type<SpectralPacket> type() {
        return TYPE;
    }
}
