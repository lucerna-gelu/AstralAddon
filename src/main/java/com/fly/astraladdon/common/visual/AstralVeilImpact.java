package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.AstralVeilEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record AstralVeilImpact(Vec3 point, Vec3 normal) implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, AstralVeilImpact> STREAM_CODEC = StreamCodec.composite(
            BladeVisualEffect.POSITION, AstralVeilImpact::point,
            StarShieldImpact.DIRECTION, AstralVeilImpact::normal,
            AstralVeilImpact::new);
    public static final VisualEffectTypes.EffectType<AstralVeilImpact> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("astral_veil_impact"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        AstralVeilEffects.hit(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
