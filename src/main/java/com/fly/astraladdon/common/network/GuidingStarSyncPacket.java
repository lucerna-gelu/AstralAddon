package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import javax.annotation.Nullable;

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
        @Nullable ResourceLocation ceremonyId,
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
                null, -1, 0, 0, 0, -1);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) ->
                context.enqueueWork(() -> GuidingStarRitual.handleClientSync(packet)));
    }

    public GuidingStarGeometry buildGeometry() {
        return new GuidingStarGeometry(new Vec3(this.originX, this.originY, this.originZ),
                Direction.from2DDataValue(this.facing2d), this.pathSeed);
    }

    public WishEffectPalette buildWishPalette() {
        return WishEffectPalette.of(this.wishPrimaryRgb, this.wishSecondaryRgb, this.wishCoreRgb,
                WishEffectPalette.WhisperMotif.byOrdinal(this.wishMotifOrdinal));
    }

    @Override
    public Type<GuidingStarSyncPacket> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, GuidingStarSyncPacket packet) {
        buf.writeBoolean(packet.active);
        buf.writeVarInt(packet.ownerId);
        if (!packet.active) return;
        buf.writeDouble(packet.originX);
        buf.writeDouble(packet.originY);
        buf.writeDouble(packet.originZ);
        buf.writeByte(packet.facing2d);
        buf.writeLong(packet.pathSeed);
        buf.writeByte(packet.phaseOrdinal);
        buf.writeVarLong(packet.startTick);
        buf.writeVarLong(packet.phaseTick);
        buf.writeVarInt(packet.maxUnlockedNode);
        buf.writeVarInt(packet.guidingStarNode);
        buf.writeVarInt(packet.minActiveNode);
        buf.writeBoolean(packet.courtyardUnlocked);
        buf.writeVarLong(packet.courtyardUnlockTick);
        buf.writeUtf(packet.whisperKey, 128);
        buf.writeVarLong(packet.whisperTick);
        buf.writeInt(packet.wishPrimaryRgb);
        buf.writeInt(packet.wishSecondaryRgb);
        buf.writeInt(packet.wishCoreRgb);
        buf.writeByte(packet.wishMotifOrdinal);
        buf.writeBoolean(packet.ceremonyId != null);
        if (packet.ceremonyId != null) {
            buf.writeResourceLocation(packet.ceremonyId);
        }
        buf.writeVarInt(packet.offeringEntityId);
        buf.writeDouble(packet.offeringStartX);
        buf.writeDouble(packet.offeringStartY);
        buf.writeDouble(packet.offeringStartZ);
        buf.writeVarInt(packet.rewardEntityId);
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
                buf.readBoolean() ? buf.readResourceLocation() : null,
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt()
        );
    }
}
