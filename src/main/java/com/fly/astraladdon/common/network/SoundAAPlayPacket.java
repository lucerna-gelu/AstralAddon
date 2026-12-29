package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> Client sound packet for SoundBindingsAA composite sounds.
 * Sends a single lightweight packet carrying the AstralAddon sound ID so the client can
 * expand all staggered layers locally and bind Minecraft's accessibility subtitle strictly
 * to the addon's own subtitle key (preventing vanilla/upstream subtitles from leaking).
 */
public record SoundAAPlayPacket(
        ResourceLocation soundId,
        int sourceOrdinal,
        double x,
        double y,
        double z,
        float pitch,
        boolean personal
) implements CustomPacketPayload {
    public static final Type<SoundAAPlayPacket> TYPE = new Type<>(AstralAddon.key("sound_play"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SoundAAPlayPacket> CODEC = StreamCodec.of(
            SoundAAPlayPacket::write, SoundAAPlayPacket::read);

    public static SoundAAPlayPacket world(ResourceLocation soundId, SoundSource source,
                                          double x, double y, double z, float pitch) {
        return new SoundAAPlayPacket(soundId, source.ordinal(), x, y, z, pitch, false);
    }

    public static SoundAAPlayPacket personal(ResourceLocation soundId, SoundSource source, float pitch) {
        return new SoundAAPlayPacket(soundId, source.ordinal(), 0.0, 0.0, 0.0, pitch, true);
    }

    private static void write(RegistryFriendlyByteBuf buf, SoundAAPlayPacket p) {
        buf.writeResourceLocation(p.soundId);
        buf.writeVarInt(p.sourceOrdinal);
        buf.writeBoolean(p.personal);
        if (!p.personal) {
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
        }
        buf.writeFloat(p.pitch);
    }

    private static SoundAAPlayPacket read(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int ord = buf.readVarInt();
        boolean personal = buf.readBoolean();
        double x = 0.0, y = 0.0, z = 0.0;
        if (!personal) {
            x = buf.readDouble();
            y = buf.readDouble();
            z = buf.readDouble();
        }
        float pitch = buf.readFloat();
        return new SoundAAPlayPacket(id, ord, x, y, z, pitch, personal);
    }

    @Override
    public Type<SoundAAPlayPacket> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, SoundAAPlayPacket::handle);
    }

    private static void handle(SoundAAPlayPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketBridge.handleSoundPlay(packet));
    }
}
