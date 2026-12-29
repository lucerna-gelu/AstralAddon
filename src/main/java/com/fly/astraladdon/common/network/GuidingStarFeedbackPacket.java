package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Lightweight Server -> Client feedback packet for Guiding Star / Dimmed Star events:
 * - {@link #KIND_WHISPER}: display a standalone divine whisper (+ optional hint)
 * - {@link #KIND_DISSOLVE}: shatter an active Stairway / Courtyard into swirling starlight motes
 * - {@link #KIND_TOUCHDOWN}: burst a protective starlight ring around the player on safe landing
 */
public record GuidingStarFeedbackPacket(
        int kind,
        double x,
        double y,
        double z,
        int intA,
        int intB,
        int intC,
        long seed,
        boolean flag,
        String textA,
        String textB
) implements CustomPacketPayload {
    public static final int KIND_WHISPER = 0;
    public static final int KIND_DISSOLVE = 1;
    public static final int KIND_TOUCHDOWN = 2;

    public static final Type<GuidingStarFeedbackPacket> TYPE = new Type<>(AstralAddon.key("guiding_star_feedback"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuidingStarFeedbackPacket> CODEC = StreamCodec.of(
            GuidingStarFeedbackPacket::write, GuidingStarFeedbackPacket::read);

    public static GuidingStarFeedbackPacket whisper(String titleKey, String hintKey) {
        return new GuidingStarFeedbackPacket(KIND_WHISPER, 0, 0, 0, -1, 0, 0, 0L, false, titleKey, hintKey);
    }

    /** Sovereign constellation-summon whisper with optional BladeAttunement ordinal (-1 for no argument). */
    public static GuidingStarFeedbackPacket sovereignWhisper(String titleKey, int constellationOrdinal) {
        return new GuidingStarFeedbackPacket(KIND_WHISPER, 0, 0, 0, constellationOrdinal, 0, 0, 0L, true, titleKey, "");
    }

    public static GuidingStarFeedbackPacket dissolve(GuidingStarGeometry geo, int minActiveNode,
                                                     int maxUnlockedNode, boolean courtyardUnlocked) {
        Vec3 o = geo.origin();
        return new GuidingStarFeedbackPacket(KIND_DISSOLVE, o.x, o.y, o.z,
                geo.startFacing().get2DDataValue(), maxUnlockedNode, minActiveNode, geo.pathSeed(), courtyardUnlocked, "", "");
    }

    public static GuidingStarFeedbackPacket touchdown(Vec3 pos) {
        return new GuidingStarFeedbackPacket(KIND_TOUCHDOWN, pos.x, pos.y, pos.z, 0, 0, 0, 0L, false, "", "");
    }

    private static void write(RegistryFriendlyByteBuf buf, GuidingStarFeedbackPacket p) {
        buf.writeVarInt(p.kind);
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        buf.writeVarInt(p.intA);
        buf.writeVarInt(p.intB);
        buf.writeVarInt(p.intC);
        buf.writeLong(p.seed);
        buf.writeBoolean(p.flag);
        buf.writeUtf(p.textA, 128);
        buf.writeUtf(p.textB, 128);
    }

    private static GuidingStarFeedbackPacket read(RegistryFriendlyByteBuf buf) {
        return new GuidingStarFeedbackPacket(
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readLong(),
                buf.readBoolean(),
                buf.readUtf(128),
                buf.readUtf(128)
        );
    }

    @Override
    public Type<GuidingStarFeedbackPacket> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, GuidingStarFeedbackPacket::handle);
    }

    private static void handle(GuidingStarFeedbackPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketBridge.handleGuidingStarFeedback(packet));
    }
}
