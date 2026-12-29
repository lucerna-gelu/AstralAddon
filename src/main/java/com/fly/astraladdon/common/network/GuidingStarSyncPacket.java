package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Server -> Client sync payload for a Guiding Star winding stairway & Astral Courtyard ritual.
 */
public record GuidingStarSyncPacket(
        boolean active,
        int ownerId,
        double originX,
        double originY,
        double originZ,
        int facing2d,
        long pathSeed,
        int phaseOrdinal,
        long startTick,
        long phaseTick,
        int maxUnlockedNode,
        int guidingStarNode,
        int minActiveNode,
        boolean courtyardUnlocked,
        long courtyardUnlockTick,
        String whisperKey,
        long whisperTick,
        int wishPrimaryRgb,
        int wishSecondaryRgb,
        int wishCoreRgb,
        int wishMotifOrdinal,
        int offeringEntityId,
        double offeringStartX,
        double offeringStartY,
        double offeringStartZ,
        int rewardEntityId) implements CustomPacketPayload {

    public static final Type<GuidingStarSyncPacket> TYPE = new Type<>(AstralAddon.key("guiding_star_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GuidingStarSyncPacket> CODEC = StreamCodec.of(
            GuidingStarSyncPacket::write, GuidingStarSyncPacket::read);

    public static GuidingStarSyncPacket inactive(int ownerId) {
        WishEffectPalette def = WishEffectPalette.DEFAULT;
        return new GuidingStarSyncPacket(false, ownerId, 0, 0, 0, 0, 0L, 0, 0L, 0L,
                0, 0, 0, false, -1L, "", -1000L,
                def.primaryRgb(), def.secondaryRgb(), def.coreRgb(), def.whisperMotif().ordinal(),
                -1, 0, 0, 0, -1);
    }

    private static void write(RegistryFriendlyByteBuf buf, GuidingStarSyncPacket p) {
        buf.writeBoolean(p.active);
        buf.writeVarInt(p.ownerId);
        if (!p.active) return;
        buf.writeDouble(p.originX);
        buf.writeDouble(p.originY);
        buf.writeDouble(p.originZ);
        buf.writeByte(p.facing2d);
        buf.writeLong(p.pathSeed);
        buf.writeByte(p.phaseOrdinal);
        buf.writeVarLong(p.startTick);
        buf.writeVarLong(p.phaseTick);
        buf.writeVarInt(p.maxUnlockedNode);
        buf.writeVarInt(p.guidingStarNode);
        buf.writeVarInt(p.minActiveNode);
        buf.writeBoolean(p.courtyardUnlocked);
        buf.writeVarLong(p.courtyardUnlockTick);
        buf.writeUtf(p.whisperKey, 128);
        buf.writeVarLong(p.whisperTick);
        buf.writeInt(p.wishPrimaryRgb);
        buf.writeInt(p.wishSecondaryRgb);
        buf.writeInt(p.wishCoreRgb);
        buf.writeByte(p.wishMotifOrdinal);
        buf.writeVarInt(p.offeringEntityId);
        buf.writeDouble(p.offeringStartX);
        buf.writeDouble(p.offeringStartY);
        buf.writeDouble(p.offeringStartZ);
        buf.writeVarInt(p.rewardEntityId);
    }

    private static GuidingStarSyncPacket read(RegistryFriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        int ownerId = buf.readVarInt();
        if (!active) return inactive(ownerId);
        return new GuidingStarSyncPacket(
                true,
                ownerId,
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readByte(),
                buf.readLong(),
                buf.readByte(),
                buf.readVarLong(),
                buf.readVarLong(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readVarLong(),
                buf.readUtf(128),
                buf.readVarLong(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readByte(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt()
        );
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) ->
                context.enqueueWork(() -> GuidingStarRitual.handleClientSync(packet)));
    }

    public GuidingStarGeometry buildGeometry() {
        return new GuidingStarGeometry(new Vec3(originX, originY, originZ),
                Direction.from2DDataValue(facing2d), pathSeed);
    }

    public WishEffectPalette buildWishPalette() {
        return WishEffectPalette.of(wishPrimaryRgb, wishSecondaryRgb, wishCoreRgb,
                WishEffectPalette.WhisperMotif.byOrdinal(wishMotifOrdinal));
    }

    @Override
    public Type<GuidingStarSyncPacket> type() {
        return TYPE;
    }
}
