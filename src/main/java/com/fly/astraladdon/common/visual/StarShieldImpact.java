package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.StarShieldEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record StarShieldImpact(int playerId, Vec3 direction, float before, float after)
        implements VisualEffectTypes.Effect {

    static final StreamCodec<RegistryFriendlyByteBuf, Vec3> DIRECTION = StreamCodec.composite(
            ByteBufCodecs.FLOAT, direction -> (float) direction.x,
            ByteBufCodecs.FLOAT, direction -> (float) direction.y,
            ByteBufCodecs.FLOAT, direction -> (float) direction.z,
            Vec3::new);
    private static final StreamCodec<RegistryFriendlyByteBuf, StarShieldImpact> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StarShieldImpact::playerId,
            DIRECTION, StarShieldImpact::direction,
            ByteBufCodecs.FLOAT, StarShieldImpact::before,
            ByteBufCodecs.FLOAT, StarShieldImpact::after,
            StarShieldImpact::new);
    public static final VisualEffectTypes.EffectType<StarShieldImpact> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("star_shield_impact"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        StarShieldEffects.shatter(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
