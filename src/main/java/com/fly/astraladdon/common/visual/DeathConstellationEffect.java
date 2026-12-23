package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.DeathConstellationEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

public record DeathConstellationEffect(
        int entityId,
        UUID entityUuid,
        Vec3 center,
        float width,
        float height,
        int glowColor,
        int absorberId,
        int flightTicks,
        boolean absorbMainStar)
        implements VisualEffectTypes.Effect {
    private static final StreamCodec<RegistryFriendlyByteBuf, DeathConstellationEffect> CODEC = StreamCodec.of(
            DeathConstellationEffect::write, DeathConstellationEffect::read);
    public static final VisualEffectTypes.EffectType<DeathConstellationEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("death_constellation"), CODEC);

    private static void write(RegistryFriendlyByteBuf buf, DeathConstellationEffect effect) {
        buf.writeVarInt(effect.entityId);
        UUIDUtil.STREAM_CODEC.encode(buf, effect.entityUuid);
        BladeVisualEffect.POSITION.encode(buf, effect.center);
        buf.writeFloat(effect.width);
        buf.writeFloat(effect.height);
        buf.writeInt(effect.glowColor);
        buf.writeVarInt(effect.absorberId);
        buf.writeVarInt(effect.flightTicks);
        buf.writeBoolean(effect.absorbMainStar);
    }

    private static DeathConstellationEffect read(RegistryFriendlyByteBuf buf) {
        return new DeathConstellationEffect(
                buf.readVarInt(),
                UUIDUtil.STREAM_CODEC.decode(buf),
                BladeVisualEffect.POSITION.decode(buf),
                buf.readFloat(),
                buf.readFloat(),
                buf.readInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean());
    }

    /** Replaces the death visuals for a confirmed kill. Call on the logical server. */
    public static void send(LivingEntity victim, int glowColor) {
        var effect = new DeathConstellationEffect(victim.getId(), victim.getUUID(), victim.getBoundingBox().getCenter(),
                victim.getBbWidth(), victim.getBbHeight(), glowColor, -1, 0, false);
        PacketDistributor.sendToPlayersTrackingEntity(victim, PktPlayVisualEffect.playEffect(effect));
    }

    /** Sends a death constellation that returns its stars to an equipped absorber, even beyond entity tracking range. */
    public static void send(LivingEntity victim, int glowColor, ServerPlayer absorber, int flightTicks, boolean absorbMainStar) {
        var effect = new DeathConstellationEffect(victim.getId(), victim.getUUID(), victim.getBoundingBox().getCenter(),
                victim.getBbWidth(), victim.getBbHeight(), glowColor, absorber.getId(), flightTicks, absorbMainStar);
        var packet = PktPlayVisualEffect.playEffect(effect);
        PacketDistributor.sendToPlayersTrackingEntity(victim, packet);
        PacketDistributor.sendToPlayer(absorber, packet);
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
