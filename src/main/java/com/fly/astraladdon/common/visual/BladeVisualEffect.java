package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeEffects;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public record BladeVisualEffect(Kind kind, int entityId, Vec3 position, int bladeId, float radius)
        implements VisualEffectTypes.Effect {

    static final StreamCodec<RegistryFriendlyByteBuf, Vec3> POSITION = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x,
            ByteBufCodecs.DOUBLE, Vec3::y,
            ByteBufCodecs.DOUBLE, Vec3::z,
            Vec3::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, BladeVisualEffect> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(Kind::byOrdinal, Kind::ordinal), BladeVisualEffect::kind,
            ByteBufCodecs.VAR_INT, BladeVisualEffect::entityId,
            POSITION, BladeVisualEffect::position,
            ByteBufCodecs.VAR_INT, BladeVisualEffect::bladeId,
            ByteBufCodecs.FLOAT, BladeVisualEffect::radius,
            BladeVisualEffect::new);
    public static final VisualEffectTypes.EffectType<BladeVisualEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("blade_visual"), STREAM_CODEC);

    public BladeVisualEffect(Kind kind, int entityId, Vec3 position) {
        this(kind, entityId, position, -1, 0F);
    }

    public static void sendDial(ServerLevel level, int victimId, Vec3 impact, int bladeId, float radius) {
        new BladeVisualEffect(Kind.HOROLOGIUM_DIAL, victimId, impact, bladeId, radius)
                .sendToNearby(level, BlockPos.containing(impact));
    }

    public static void send(ServerLevel level, Kind kind, Entity at) {
        send(level, kind, at.getBoundingBox().getCenter(), at.getId());
    }

    public static void send(ServerLevel level, Kind kind, Vec3 position, int entityId) {
        send(level, kind, position, entityId, -1);
    }

    public static void send(ServerLevel level, Kind kind, Vec3 position, int entityId, int bladeId) {
        new BladeVisualEffect(kind, entityId, position, bladeId, 0F)
                .sendToNearby(level, BlockPos.containing(position));
    }

    public static void sendRadius(ServerLevel level, Kind kind, Vec3 position, int entityId, int bladeId, float radius) {
        new BladeVisualEffect(kind, entityId, position, bladeId, radius)
                .sendToNearby(level, BlockPos.containing(position));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        BladeEffects.play(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    public enum Kind {

        ARMOR_PIERCE, STARFIRE_EMBERS, ECHO_SHATTER, TIME_STOP, FORNAX_DESCENT, FORNAX_IMPACT, OCTANS_SLOW,
        HOROLOGIUM_DIAL, BOOTES_LINK, BOOTES_END, WARD_GAIN, LEECH_GAIN, TREASURE_SPARKLE, LUCERNA_HIT,
        TRAIL_PULSE, AERIAL_CLEAVE_CHARGE, AERIAL_CLEAVE_IMPACT, RIFT_DEPART, RIFT_ARRIVE, RIFT_VANISH;

        private static final Kind[] VALUES = values();

        static Kind byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }
    }
}
