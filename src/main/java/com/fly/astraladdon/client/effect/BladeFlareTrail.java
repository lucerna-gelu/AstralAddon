package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.patreon.FlareColor;
import hellfirepvp.astralsorcery.common.patreon.PatreonEffect;
import hellfirepvp.astralsorcery.common.patreon.PatreonEffectHelper;
import hellfirepvp.astralsorcery.common.patreon.type.TypeFlare;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.LogicalSide;

public class BladeFlareTrail {

    private static final BladeAttunement[] STARS = BladeAttunement.values();
    private static final ColorWrapper WHITE_FLARE_1 = ColorWrapper.of(255, 242, 204);
    private static final ColorWrapper WHITE_FLARE_2 = ColorWrapper.of(214, 236, 255);
    private static final ColorWrapper DARK_FLARE_1 = ColorWrapper.of(108, 66, 214);
    private static final ColorWrapper DARK_FLARE_2 = ColorWrapper.of(58, 36, 128);

    public static void emit(AstralBladeEntity blade) {
        if (blade.isVoidHidden()) {
            return;
        }
        Vec3 previous = blade.getPosition(0.0F);
        if (blade.position().distanceToSqr(previous) > 16.0) {
            return;
        }
        RandomSource random = blade.getRandom();
        int lifetime = 30 + random.nextInt(15);
        float scale = 0.15F + random.nextFloat() * 0.1F;
        // The sword renders between its previous and current tick positions.
        Vector3 forward = new Vector3(blade.position().subtract(previous).normalize());
        Vector3 anchor = new Vector3(previous).subtract(forward.copy().multiply(0.08F));
        Vector3 offset = Vector3.random(random).multiply(0.08F);
        Vector3 position = trailPosition(anchor, forward, offset);
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE);

        ColorWrapper primaryColor = resolvePrimaryColor(blade, random);
        particles.spawn(position)
                .setScale(scale)
                .alpha(FXAlphaFunction.FADE_OUT)
                .color(FXColorFunction.constant(primaryColor))
                .setGravity(Vector3.y(0.00035F))
                .setMaxAge(lifetime);

        int mask = blade.visualAttunements();
        int count = Integer.bitCount(mask);
        Vector3 speckPosition = count == 0 ? position : trailPosition(anchor, forward,
                offset.add(Vector3.random(random).multiply(0.052F * Math.min(5, count))));
        VFXFacingParticle speck = particles.spawn(speckPosition)
                .setScale(scale * 0.3F)
                .alpha(FXAlphaFunction.FADE_OUT);
        if (count > 0) {
            for (int skip = random.nextInt(count); skip > 0; skip--) {
                mask &= mask - 1;
            }
            speck.color(FXColorFunction.constant(BladeEffects.color(STARS[Integer.numberOfTrailingZeros(mask)]).brighter()));
        }
        speck.setGravity(Vector3.y(0.00035F)).setMaxAge(lifetime - 5);
    }

    private static ColorWrapper resolvePrimaryColor(AstralBladeEntity blade, RandomSource random) {
        if (blade.isDarkTwin()) {
            return random.nextInt(3) == 0 ? DARK_FLARE_1 : DARK_FLARE_2;
        }
        if (blade.isSovereign()) {
            return random.nextInt(3) == 0 ? WHITE_FLARE_1 : WHITE_FLARE_2;
        }
        return sampleFlareColor(ownerFlareColor(blade), random);
    }

    private static Vector3 trailPosition(Vector3 anchor, Vector3 forward, Vector3 offset) {
        double advance = Math.max(0, offset.dot(forward));
        return anchor.copy().add(offset).subtract(forward.copy().multiply(advance));
    }

    private static FlareColor ownerFlareColor(AstralBladeEntity blade) {
        if (blade.level().getEntity(blade.visualOwner()) instanceof Player owner) {
            for (PatreonEffect effect : PatreonEffectHelper.getPatreonEffects(LogicalSide.CLIENT, owner.getUUID())) {
                if (effect instanceof TypeFlare flare) {
                    return flare.getFlareColor();
                }
            }
        }
        return FlareColor.STANDARD;
    }

    private static ColorWrapper sampleFlareColor(FlareColor flare, RandomSource random) {
        if (flare == FlareColor.RAINBOW) {
            return ColorWrapper.ofHSB(random.nextFloat(), 1F, 1F);
        }
        return random.nextInt(3) == 0 ? flare.color1 : flare.color2;
    }
}
