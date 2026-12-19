package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

public record DeathConstellationEffect(int entityId, UUID entityUuid, Vec3 center, float width, float height, int glowColor)
        implements VisualEffectTypes.Effect {
    private static final StreamCodec<RegistryFriendlyByteBuf, DeathConstellationEffect> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DeathConstellationEffect::entityId,
            UUIDUtil.STREAM_CODEC, DeathConstellationEffect::entityUuid,
            BladeVisualEffect.POSITION, DeathConstellationEffect::center,
            ByteBufCodecs.FLOAT, DeathConstellationEffect::width,
            ByteBufCodecs.FLOAT, DeathConstellationEffect::height,
            ByteBufCodecs.INT, DeathConstellationEffect::glowColor,
            DeathConstellationEffect::new);
    public static final VisualEffectTypes.EffectType<DeathConstellationEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("death_constellation"), CODEC);

    /** Replaces the death visuals for a confirmed kill. Call on the logical server. */
    public static void send(LivingEntity victim, int glowColor) {
        var effect = new DeathConstellationEffect(victim.getId(), victim.getUUID(), victim.getBoundingBox().getCenter(),
                victim.getBbWidth(), victim.getBbHeight(), glowColor);
        PacketDistributor.sendToPlayersTrackingEntity(victim, PktPlayVisualEffect.playEffect(effect));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        DeathConstellationEffects.play(this);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
