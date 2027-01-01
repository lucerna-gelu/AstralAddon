package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.SpectralEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record SpectralEffect(Kind kind, int playerId, Vec3 position, int stage, int maxStage, Vec3 direction)
        implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, Vec3> POSITION = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x,
            ByteBufCodecs.DOUBLE, Vec3::y,
            ByteBufCodecs.DOUBLE, Vec3::z,
            Vec3::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, SpectralEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(Kind::byOrdinal, Kind::ordinal), SpectralEffect::kind,
            ByteBufCodecs.VAR_INT, SpectralEffect::playerId,
            POSITION, SpectralEffect::position,
            ByteBufCodecs.VAR_INT, SpectralEffect::stage,
            ByteBufCodecs.VAR_INT, SpectralEffect::maxStage,
            POSITION, SpectralEffect::direction,
            SpectralEffect::new);
    public static final VisualEffectTypes.EffectType<SpectralEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("spectral_visual"), STREAM_CODEC);

    public SpectralEffect {
        maxStage = Math.max(1, maxStage);
    }

    public static void send(ServerLevel level, Kind kind, int playerId, Vec3 position, int stage, int maxStage) {
        send(level, kind, playerId, position, stage, maxStage, Vec3.ZERO);
    }

    public static void send(ServerLevel level, Kind kind, int playerId, Vec3 position, int stage, int maxStage, Vec3 direction) {
        new SpectralEffect(kind, playerId, position, stage, maxStage, direction)
                .sendToNearby(level, BlockPos.containing(position));
    }

    public float progress() {
        return Mth.clamp(this.stage / (float) this.maxStage, 0.0F, 1.0F);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        SpectralEffects.play(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    public enum Kind {

        GRANT,
        ADAPT_STEP,
        ADAPT_COMPLETE,
        PHASE_PASS,
        PHASE_SHIFT;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }
    }
}
