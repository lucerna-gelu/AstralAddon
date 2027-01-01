package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record DimmedStarEffectPacket(
        int kind,
        int entityId,
        int index,
        boolean flag,
        double x,
        double y,
        double z,
        List<BlockPos> points
) implements CustomPacketPayload {

    public static final int KIND_ARTIFACT_AWAKEN = 0;
    public static final int KIND_LUMEN_PULSE = 1;
    public static final int KIND_LUMEN_MERGE_START = 2;
    public static final int KIND_LUMEN_MERGE_BURST = 3;
    public static final int KIND_CONSTELLATION_CALL = 4;
    public static final int KIND_FIVE_STAR_START = 5;
    public static final int KIND_FIVE_STAR_BURST = 6;

    public static final Type<DimmedStarEffectPacket> TYPE = new Type<>(AstralAddon.key("dimmed_star_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DimmedStarEffectPacket> CODEC = StreamCodec.of(
            DimmedStarEffectPacket::write, DimmedStarEffectPacket::read);

    public static DimmedStarEffectPacket artifactAwaken(Vec3 pos) {
        return new DimmedStarEffectPacket(KIND_ARTIFACT_AWAKEN, -1, 0, false, pos.x, pos.y, pos.z, List.of());
    }

    public static DimmedStarEffectPacket lumenPulse(int entityId, Vec3 pos, int lumenIndex, boolean completed) {
        return new DimmedStarEffectPacket(KIND_LUMEN_PULSE, entityId, lumenIndex, completed, pos.x, pos.y, pos.z, List.of());
    }

    public static DimmedStarEffectPacket lumenMergeStart(int entityId, Vec3 pos) {
        return new DimmedStarEffectPacket(KIND_LUMEN_MERGE_START, entityId, 0, false, pos.x, pos.y, pos.z, List.of());
    }

    public static DimmedStarEffectPacket lumenMergeBurst(Vec3 pos) {
        return new DimmedStarEffectPacket(KIND_LUMEN_MERGE_BURST, -1, 0, false, pos.x, pos.y, pos.z, List.of());
    }

    public static DimmedStarEffectPacket constellationCall(int entityId, BlockPos crystalPos, Vec3 starPos, int cstIndex) {
        return new DimmedStarEffectPacket(KIND_CONSTELLATION_CALL, entityId, cstIndex, false,
                starPos.x, starPos.y, starPos.z, List.of(crystalPos));
    }

    public static DimmedStarEffectPacket fiveStarStart(int entityId, Vec3 starPos, List<BlockPos> crystalPositions) {
        return new DimmedStarEffectPacket(KIND_FIVE_STAR_START, entityId, 0, false,
                starPos.x, starPos.y, starPos.z, crystalPositions);
    }

    public static DimmedStarEffectPacket fiveStarBurst(Vec3 pos) {
        return new DimmedStarEffectPacket(KIND_FIVE_STAR_BURST, -1, 0, false, pos.x, pos.y, pos.z, List.of());
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, DimmedStarEffectPacket::handle);
    }

    @Override
    public Type<DimmedStarEffectPacket> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, DimmedStarEffectPacket packet) {
        buf.writeVarInt(packet.kind);
        buf.writeVarInt(packet.entityId);
        buf.writeVarInt(packet.index);
        buf.writeBoolean(packet.flag);
        buf.writeDouble(packet.x);
        buf.writeDouble(packet.y);
        buf.writeDouble(packet.z);
        buf.writeVarInt(packet.points.size());
        for (BlockPos pos : packet.points) {
            buf.writeBlockPos(pos);
        }
    }

    private static DimmedStarEffectPacket read(RegistryFriendlyByteBuf buf) {
        int kind = buf.readVarInt();
        int entityId = buf.readVarInt();
        int index = buf.readVarInt();
        boolean flag = buf.readBoolean();
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        int count = buf.readVarInt();
        List<BlockPos> points = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            points.add(buf.readBlockPos());
        }
        return new DimmedStarEffectPacket(kind, entityId, index, flag, x, y, z, points);
    }

    private static void handle(DimmedStarEffectPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketBridge.handleDimmedStarEffect(packet));
    }
}
