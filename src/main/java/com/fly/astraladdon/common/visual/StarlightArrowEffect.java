package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.StarlightArrowEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

public record StarlightArrowEffect(int arrowId, Vec3 position, Vec3 direction, Vec3 start, boolean falling, Kind kind)
        implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, StarlightArrowEffect> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StarlightArrowEffect::arrowId,
            BladeVisualEffect.POSITION, StarlightArrowEffect::position,
            BladeVisualEffect.POSITION, StarlightArrowEffect::direction,
            BladeVisualEffect.POSITION, StarlightArrowEffect::start,
            ByteBufCodecs.BOOL, StarlightArrowEffect::falling,
            NeoForgeStreamCodecs.enumCodec(Kind.class), StarlightArrowEffect::kind,
            StarlightArrowEffect::new);
    public static final VisualEffectTypes.EffectType<StarlightArrowEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("starlight_arrow"), CODEC);

    public static StarlightArrowEffect impact(int arrowId, Vec3 start, Vec3 motion, AABB target,
                                              boolean falling, boolean terminal) {
        Vec3 end = start.add(motion);
        Vec3 direction = motion.lengthSqr() > 1.0E-8 ? motion.normalize() : new Vec3(0, -1, 0);
        // The default arrow hit result only supplies the entity's base position.
        Vec3 contact = target.clip(start, end).or(() -> target.inflate(0.3).clip(start, end))
                .orElse(target.getCenter());
        return new StarlightArrowEffect(arrowId, contact.subtract(direction.scale(0.08)), direction, start,
                falling, terminal ? Kind.FINAL_IMPACT : Kind.IMPACT);
    }

    public static StarlightArrowEffect blockImpact(int arrowId, Vec3 start, Vec3 motion, Vec3 hitLocation,
                                                   boolean falling) {
        Vec3 direction = motion.lengthSqr() > 1.0E-8 ? motion.normalize() : new Vec3(0, -1, 0);
        return new StarlightArrowEffect(arrowId, hitLocation, direction, start, falling, Kind.BLOCK_IMPACT);
    }

    public static StarlightArrowEffect dissolve(int arrowId, Vec3 position, Vec3 direction, boolean falling) {
        return new StarlightArrowEffect(arrowId, position, direction, position, falling, Kind.DISSOLVE);
    }

    public void send(ServerLevel level) {
        PacketDistributor.sendToPlayersNear(level, null, this.position.x, this.position.y, this.position.z,
                this.kind == Kind.DISSOLVE ? 48 : 192, PktPlayVisualEffect.playEffect(this));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        StarlightArrowEffects.play(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    public enum Kind {

        IMPACT, FINAL_IMPACT, BLOCK_IMPACT, DISSOLVE
    }
}
