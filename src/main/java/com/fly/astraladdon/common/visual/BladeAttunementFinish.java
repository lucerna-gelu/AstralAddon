package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeAttunementEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

// Altar updates clear the active recipe on both cancellation and success.
public record BladeAttunementFinish(BlockPos altar, ResourceLocation constellation) implements VisualEffectTypes.Effect {

    public static final VisualEffectTypes.EffectType<BladeAttunementFinish> TYPE = new VisualEffectTypes.EffectType<>(
            AstralAddon.key("blade_attunement_finish"), StreamCodec.composite(
                    BlockPos.STREAM_CODEC, BladeAttunementFinish::altar,
                    ResourceLocation.STREAM_CODEC, BladeAttunementFinish::constellation,
                    BladeAttunementFinish::new));

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        BladeAttunement star = BladeAttunement.fromId(this.constellation);
        if (star != null) {
            BladeAttunementEffects.finish(this.altar, star.constellation(), random);
        }
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
