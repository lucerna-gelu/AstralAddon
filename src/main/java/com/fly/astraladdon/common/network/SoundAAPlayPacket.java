package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Sends the sound event ID so the client expands composite layers locally and binds only our subtitle key.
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
        return new SoundAAPlayPacket(soundId, source.ordinal(), 0.0D, 0.0D, 0.0D, pitch, true);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, SoundAAPlayPacket::handle);
    }

    @Override
    public Type<SoundAAPlayPacket> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, SoundAAPlayPacket packet) {
        buf.writeResourceLocation(packet.soundId);
        buf.writeVarInt(packet.sourceOrdinal);
        buf.writeBoolean(packet.personal);
        if (!packet.personal) {
            buf.writeDouble(packet.x);
            buf.writeDouble(packet.y);
            buf.writeDouble(packet.z);
        }
        buf.writeFloat(packet.pitch);
    }

    private static SoundAAPlayPacket read(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int ordinal = buf.readVarInt();
        boolean personal = buf.readBoolean();
        double x = 0.0D;
        double y = 0.0D;
        double z = 0.0D;
        if (!personal) {
            x = buf.readDouble();
            y = buf.readDouble();
            z = buf.readDouble();
        }
        float pitch = buf.readFloat();
        return new SoundAAPlayPacket(id, ordinal, x, y, z, pitch, personal);
    }

    private static void handle(SoundAAPlayPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketBridge.handleSoundPlay(packet));
    }
}
