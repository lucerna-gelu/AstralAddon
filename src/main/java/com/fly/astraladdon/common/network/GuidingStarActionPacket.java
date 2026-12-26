package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> Server packet sent when the player right-clicks the floating 3D Guiding Star
 * inside the summit Astral Courtyard to dissolve the courtyard and exit cleanly.
 */
public record GuidingStarActionPacket(int action) implements CustomPacketPayload {
    public static final int ACTION_EXIT_COURTYARD = 1;

    public static final Type<GuidingStarActionPacket> TYPE = new Type<>(AstralAddon.key("guiding_star_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuidingStarActionPacket> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVarInt(p.action),
            buf -> new GuidingStarActionPacket(buf.readVarInt()));

    @Override
    public Type<GuidingStarActionPacket> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(AstralAddon.MODID).playToServer(TYPE, CODEC, GuidingStarActionPacket::handle);
    }

    private static void handle(GuidingStarActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (packet.action == ACTION_EXIT_COURTYARD && context.player() instanceof ServerPlayer player) {
                GuidingStarRitual.tryExitCourtyard(player);
            }
        });
    }
}
