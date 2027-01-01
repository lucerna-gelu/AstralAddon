package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RainySeasonEffects;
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

public record RainySeasonEffect(Kind kind, int sourceId, int trackedEntityId, Vec3 anchor)
        implements VisualEffectTypes.Effect {

    public static final int ENDED = -2;
    public static final int STATIONARY = -1;

    private static final StreamCodec<RegistryFriendlyByteBuf, RainySeasonEffect> STREAM_CODEC = StreamCodec.of(
            RainySeasonEffect::write, RainySeasonEffect::read);
    public static final VisualEffectTypes.EffectType<RainySeasonEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("rainy_season"), STREAM_CODEC);

    public static RainySeasonEffect umbrellaField(int ownerId, Vec3 anchor) {
        return new RainySeasonEffect(Kind.UMBRELLA_FIELD, ownerId, ownerId, anchor);
    }

    public static RainySeasonEffect umbrellaEnd(int ownerId, Vec3 anchor) {
        return new RainySeasonEffect(Kind.UMBRELLA_FIELD, ownerId, ENDED, anchor);
    }

    public static RainySeasonEffect downpourField(int fieldId, int trackedEntityId, Vec3 anchor) {
        return new RainySeasonEffect(Kind.DOWNPOUR_FIELD, fieldId, trackedEntityId, anchor);
    }

    public static RainySeasonEffect downpourEnd(int fieldId, Vec3 anchor) {
        return new RainySeasonEffect(Kind.DOWNPOUR_FIELD, fieldId, ENDED, anchor);
    }

    public static RainySeasonEffect starImpact(Vec3 point) {
        return new RainySeasonEffect(Kind.STAR_IMPACT, 0, STATIONARY, point);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        RainySeasonEffects.handle(this);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    @Override
    public void sendToNearby(ServerLevel level, Vec3i origin) {
        // Fields can be placed far from the caster on long-range lock, so broadcast wide.
        PacketDistributor.sendToPlayersNear(level, null, origin.getX(), origin.getY(), origin.getZ(), 192,
                PktPlayVisualEffect.playEffect(this));
    }

    private static void write(RegistryFriendlyByteBuf buf, RainySeasonEffect effect) {
        buf.writeVarInt(effect.kind.ordinal());
        buf.writeVarInt(effect.sourceId);
        buf.writeVarInt(effect.trackedEntityId);
        BladeVisualEffect.POSITION.encode(buf, effect.anchor);
    }

    private static RainySeasonEffect read(RegistryFriendlyByteBuf buf) {
        return new RainySeasonEffect(
                Kind.byOrdinal(buf.readVarInt()),
                buf.readVarInt(),
                buf.readVarInt(),
                BladeVisualEffect.POSITION.decode(buf));
    }

    public enum Kind {

        UMBRELLA_FIELD,
        DOWNPOUR_FIELD,
        STAR_IMPACT;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }
    }
}
