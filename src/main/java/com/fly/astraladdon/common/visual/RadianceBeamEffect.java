package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public record RadianceBeamEffect(int ownerId, int age, Vec3 origin, Vec3 guide, Hover hover, Trace trace)
        implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, RadianceBeamEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RadianceBeamEffect::ownerId,
            ByteBufCodecs.VAR_INT, RadianceBeamEffect::age,
            BladeVisualEffect.POSITION, RadianceBeamEffect::origin,
            BladeVisualEffect.POSITION, RadianceBeamEffect::guide,
            Hover.CODEC, RadianceBeamEffect::hover,
            Trace.CODEC, RadianceBeamEffect::trace,
            RadianceBeamEffect::new);
    public static final VisualEffectTypes.EffectType<RadianceBeamEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("radiance_beam"), STREAM_CODEC);

    public List<Float> reach() {
        return this.trace.reach();
    }

    public boolean focused() {
        return this.age >= RadianceBeamPath.CHARGE_TICKS;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        RadiancePrismEffects.beam(this);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    @Override
    public void sendToNearby(ServerLevel level, Vec3i origin) {
        PacketDistributor.sendToPlayersNear(level, null, origin.getX(), origin.getY(), origin.getZ(), 96,
                PktPlayVisualEffect.playEffect(this));
    }

    public record Hover(float progress, float side, float lift) {

        public static final Hover EMPTY = new Hover(0F, 0F, 0F);

        private static final StreamCodec<RegistryFriendlyByteBuf, Hover> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Hover::progress,
                ByteBufCodecs.FLOAT, Hover::side,
                ByteBufCodecs.FLOAT, Hover::lift,
                Hover::new);
    }

    public record Trace(List<Float> reach, List<Integer> illuminated, int targetId, boolean tracking,
                        float distance, float limit) {

        public static final Trace EMPTY = new Trace(List.of(), List.of(), -1, false, 0F, 0F);

        private static final StreamCodec<RegistryFriendlyByteBuf, Trace> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()), Trace::reach,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Trace::illuminated,
                ByteBufCodecs.VAR_INT, Trace::targetId,
                ByteBufCodecs.BOOL, Trace::tracking,
                ByteBufCodecs.FLOAT, Trace::distance,
                ByteBufCodecs.FLOAT, Trace::limit,
                Trace::new);
    }
}
