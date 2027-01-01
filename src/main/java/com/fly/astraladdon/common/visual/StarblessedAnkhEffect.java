package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.StarblessedAnkhEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record StarblessedAnkhEffect(int playerId, int count) implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, StarblessedAnkhEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StarblessedAnkhEffect::playerId,
            ByteBufCodecs.VAR_INT, StarblessedAnkhEffect::count,
            StarblessedAnkhEffect::new);
    public static final VisualEffectTypes.EffectType<StarblessedAnkhEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("starblessed_ankh_transmute"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        StarblessedAnkhEffects.transmute(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
