package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeHighlightEffects;
import hellfirepvp.astralsorcery.common.network.play.PktPlayVisualEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.List;

public record BladeLucernaTargets(List<Integer> targets) implements VisualEffectTypes.Effect {

    public static final StreamCodec<RegistryFriendlyByteBuf, BladeLucernaTargets> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.VAR_INT, 4096), BladeLucernaTargets::targets,
            BladeLucernaTargets::new);
    public static final VisualEffectTypes.EffectType<BladeLucernaTargets> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("blade_lucerna_targets"), STREAM_CODEC);

    private static final ResourceLocation CHANNEL =
            PktPlayVisualEffect.playEffect(new BladeLucernaTargets(List.of())).type().id();

    public static boolean canSend(ServerPlayer player) {
        return player.connection != null && player.connection.isAcceptingMessages()
                && NetworkRegistry.hasChannel(player.connection, CHANNEL);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            BladeHighlightEffects.setLucernaTargets(level, this.targets);
        }
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
