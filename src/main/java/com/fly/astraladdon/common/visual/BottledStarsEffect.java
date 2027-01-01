package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BottledStarsEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record BottledStarsEffect(Kind kind, int entityId, Vec3 origin, Vec3 detail) implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, BottledStarsEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(Kind::byOrdinal, Kind::ordinal), BottledStarsEffect::kind,
            ByteBufCodecs.VAR_INT, BottledStarsEffect::entityId,
            BladeVisualEffect.POSITION, BottledStarsEffect::origin,
            BladeVisualEffect.POSITION, BottledStarsEffect::detail,
            BottledStarsEffect::new);
    public static final VisualEffectTypes.EffectType<BottledStarsEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("bottled_stars"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        BottledStarsEffects.play(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    public enum Kind {

        RESCUE, SHOCKWAVE, STAR_IMPACT;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }
    }
}
