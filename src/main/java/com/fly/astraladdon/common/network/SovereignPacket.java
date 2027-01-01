package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public record SovereignPacket(ResourceLocation dimension, boolean crowned, int rise, Set<UUID> crownedPlayers)
        implements CustomPacketPayload {

    private static final Type<SovereignPacket> TYPE = new Type<>(AstralAddon.key("sovereign"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SovereignPacket> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeResourceLocation(packet.dimension).writeBoolean(packet.crowned).writeInt(packet.rise);
                buf.writeVarInt(packet.crownedPlayers.size());
                for (UUID id : packet.crownedPlayers) {
                    buf.writeUUID(id);
                }
            },
            buf -> {
                ResourceLocation dim = buf.readResourceLocation();
                boolean selfCrowned = buf.readBoolean();
                int rise = buf.readInt();
                int count = buf.readVarInt();
                Set<UUID> all = new HashSet<>(count);
                for (int i = 0; i < count; i++) {
                    all.add(buf.readUUID());
                }
                return new SovereignPacket(dim, selfCrowned, rise, Set.copyOf(all));
            });

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, ctx) ->
                ctx.enqueueWork(() -> Sovereign.receive(ctx.player(), packet)));
    }

    @Override
    public Type<SovereignPacket> type() {
        return TYPE;
    }
}
