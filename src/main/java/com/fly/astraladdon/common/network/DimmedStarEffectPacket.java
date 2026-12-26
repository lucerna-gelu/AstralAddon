package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.DimmedStarCeremonyEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client visual choreography packet for all Dimmed Star awakening moments (zero vanilla pixel particles):
 * <ul>
 *   <li>{@link #KIND_ARTIFACT_AWAKEN}: Stage 0→1 twin-helix Astral stardust around the player</li>
 *   <li>{@link #KIND_LUMEN_PULSE}: colored absorption ripple (+ thin vertical transfer beam on 500/500)</li>
 *   <li>{@link #KIND_LUMEN_MERGE_START}: 14-color StarRainTrail spiraling ribbon vortex & altar start chime</li>
 *   <li>{@link #KIND_LUMEN_MERGE_BURST}: Stage 1→2 ice-blue shockwave ring, 14-block light pillar & soft mist</li>
 *   <li>{@link #KIND_CONSTELLATION_CALL}: real Astral LIGHT_BEAM_TRANSFER from a Focus Crystal to the star</li>
 *   <li>{@link #KIND_FIVE_STAR_START}: 5 simultaneous crystal beams, 5 StarRainTrail ribbons & 3 sky pillars</li>
 *   <li>{@link #KIND_FIVE_STAR_BURST}: Stage 2→3 dual ice/gold shockwaves, 5 Astral lightning arcs & radiant mist</li>
 * </ul>
 */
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

    private static void write(RegistryFriendlyByteBuf buf, DimmedStarEffectPacket p) {
        buf.writeVarInt(p.kind);
        buf.writeVarInt(p.entityId);
        buf.writeVarInt(p.index);
        buf.writeBoolean(p.flag);
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        buf.writeVarInt(p.points.size());
        for (BlockPos bp : p.points) {
            buf.writeBlockPos(bp);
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
        int n = buf.readVarInt();
        List<BlockPos> pts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            pts.add(buf.readBlockPos());
        }
        return new DimmedStarEffectPacket(kind, entityId, index, flag, x, y, z, pts);
    }

    @Override
    public Type<DimmedStarEffectPacket> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(AstralAddon.MODID).playToClient(TYPE, CODEC, DimmedStarEffectPacket::handle);
    }

    private static void handle(DimmedStarEffectPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> DimmedStarCeremonyEffects.handle(packet));
    }
}
