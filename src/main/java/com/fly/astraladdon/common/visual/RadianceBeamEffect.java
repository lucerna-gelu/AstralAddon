package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public record RadianceBeamEffect(int ownerId, int age, Vec3 origin, Vec3 aim, Trace trace)
        implements VisualEffectTypes.Effect {
    private static final StreamCodec<RegistryFriendlyByteBuf, RadianceBeamEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RadianceBeamEffect::ownerId,
            ByteBufCodecs.VAR_INT, RadianceBeamEffect::age,
            BladeVisualEffect.POSITION, RadianceBeamEffect::origin,
            BladeVisualEffect.POSITION, RadianceBeamEffect::aim,
            Trace.CODEC, RadianceBeamEffect::trace,
            RadianceBeamEffect::new);
    public static final VisualEffectTypes.EffectType<RadianceBeamEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("radiance_beam"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        RadiancePrismEffects.beam(this);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    public List<Float> reach() {
        return trace.reach();
    }

    @Override
    public void sendToNearby(ServerLevel level, Vec3i origin) {
        PacketDistributor.sendToPlayersNear(level, null, origin.getX(), origin.getY(), origin.getZ(), 96,
                PktPlayVisualEffect.playEffect(this));
    }

    public record Trace(List<Float> reach, List<Integer> illuminated) {
        public static final Trace EMPTY = new Trace(List.of(), List.of());
        private static final StreamCodec<RegistryFriendlyByteBuf, Trace> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()), Trace::reach,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Trace::illuminated,
                Trace::new);
    }
}
