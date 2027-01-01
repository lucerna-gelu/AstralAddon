package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.CelestialMantleEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record CelestialMantleGuard(int playerId, Vec3 direction, float healthWithoutGuard, float prevented)
        implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, CelestialMantleGuard> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CelestialMantleGuard::playerId,
            StarShieldImpact.DIRECTION, CelestialMantleGuard::direction,
            ByteBufCodecs.FLOAT, CelestialMantleGuard::healthWithoutGuard,
            ByteBufCodecs.FLOAT, CelestialMantleGuard::prevented,
            CelestialMantleGuard::new);
    public static final VisualEffectTypes.EffectType<CelestialMantleGuard> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("celestial_mantle_guard"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        CelestialMantleEffects.guard(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
