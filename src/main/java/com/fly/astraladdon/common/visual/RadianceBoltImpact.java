package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import hellfirepvp.astralsorcery.common.visual.VectorPosEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public class RadianceBoltImpact extends VectorPosEffect {

    public static final VisualEffectTypes.EffectType<RadianceBoltImpact> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("radiance_bolt_impact"),
                    VectorPosEffect.createCodec(RadianceBoltImpact::new));

    private RadianceBoltImpact(Vector3 point) {
        super(point);
    }

    public static RadianceBoltImpact at(Vec3 point) {
        return new RadianceBoltImpact(new Vector3(point));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        RadiancePrismEffects.boltImpact(this.getPos().toVector3d(), random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }
}
