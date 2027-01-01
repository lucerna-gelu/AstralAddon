package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.LibraEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

public record LibraEffect(Kind kind, int ownerId, int targetId, Vec3 anchor, float ratio, int duration,
                          List<Integer> linkedIds) implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, LibraEffect> STREAM_CODEC = StreamCodec.of(
            LibraEffect::write, LibraEffect::read);
    public static final VisualEffectTypes.EffectType<LibraEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("libra"), STREAM_CODEC);

    public static LibraEffect weigh(int ownerId, int attackerId, Vec3 attackerPos, float ratio) {
        return new LibraEffect(Kind.WEIGH, ownerId, attackerId, attackerPos, ratio, 14, List.of());
    }

    public static LibraEffect innocent(int ownerId, int targetId, Vec3 pos) {
        return new LibraEffect(Kind.INNOCENT, ownerId, targetId, pos, 0F, 12, List.of());
    }

    public static LibraEffect singleCast(int ownerId, int targetId, Vec3 pos, float ratio, int delayTicks) {
        return new LibraEffect(Kind.SINGLE_CAST, ownerId, targetId, pos, ratio, delayTicks, List.of());
    }

    public static LibraEffect afterlifeCast(int ownerId, int targetId, Vec3 pos, float ratio, int delayTicks) {
        return new LibraEffect(Kind.AFTERLIFE_CAST, ownerId, targetId, pos, ratio, delayTicks, List.of());
    }

    public static LibraEffect equinoxCut(int ownerId, int targetId, Vec3 pos, float ratio, boolean afterlife) {
        return new LibraEffect(Kind.EQUINOX_CUT, ownerId, targetId, pos, ratio, afterlife ? 1 : 0, List.of());
    }

    public static LibraEffect karmaSeed(int ownerId, Vec3 fromPos, float overflowRatio) {
        return new LibraEffect(Kind.KARMA_SEED, ownerId, -1, fromPos, overflowRatio, 22, List.of());
    }

    public static LibraEffect grandCharge(int ownerId, Vec3 pos, int age, List<Integer> debtorIds) {
        return new LibraEffect(Kind.GRAND_CHARGE, ownerId, -1, pos, 0F, age, debtorIds);
    }

    public static LibraEffect grandEnd(int ownerId, Vec3 pos) {
        return new LibraEffect(Kind.GRAND_END, ownerId, -1, pos, 0F, 0, List.of());
    }

    public static LibraEffect grandVerdict(int ownerId, Vec3 pos, List<Integer> debtorIds) {
        return new LibraEffect(Kind.GRAND_VERDICT, ownerId, -1, pos, 1F, 26, debtorIds);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        LibraEffects.handle(this);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    @Override
    public void sendToNearby(ServerLevel level, Vec3i origin) {
        PacketDistributor.sendToPlayersNear(level, null, origin.getX(), origin.getY(), origin.getZ(), 128,
                PktPlayVisualEffect.playEffect(this));
    }

    private static void write(RegistryFriendlyByteBuf buf, LibraEffect effect) {
        buf.writeVarInt(effect.kind.ordinal());
        buf.writeVarInt(effect.ownerId);
        buf.writeVarInt(effect.targetId);
        BladeVisualEffect.POSITION.encode(buf, effect.anchor);
        buf.writeFloat(effect.ratio);
        buf.writeVarInt(effect.duration);
        buf.writeVarInt(effect.linkedIds.size());
        for (int id : effect.linkedIds) {
            buf.writeVarInt(id);
        }
    }

    private static LibraEffect read(RegistryFriendlyByteBuf buf) {
        Kind kind = Kind.byOrdinal(buf.readVarInt());
        int ownerId = buf.readVarInt();
        int targetId = buf.readVarInt();
        Vec3 anchor = BladeVisualEffect.POSITION.decode(buf);
        float ratio = buf.readFloat();
        int duration = buf.readVarInt();
        int count = Math.min(buf.readVarInt(), 128);
        List<Integer> linked = count == 0 ? List.of() : new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            linked.add(buf.readVarInt());
        }
        return new LibraEffect(kind, ownerId, targetId, anchor, ratio, duration, linked);
    }

    public enum Kind {

        WEIGH,
        INNOCENT,
        SINGLE_CAST,
        AFTERLIFE_CAST,
        EQUINOX_CUT,
        KARMA_SEED,
        GRAND_CHARGE,
        GRAND_END,
        GRAND_VERDICT;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }
    }
}
