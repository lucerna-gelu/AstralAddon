package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.ShadersAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.resource.RenderTexture;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

public final class RadianceTargetMotes {
    private static final int CONTACT_GRACE_TICKS = 5;
    private static final ColorWrapper SILVER = ColorWrapper.opaque(0xF6F8FF);
    private static final ColorWrapper ICE = ColorWrapper.opaque(0xCEDFFF);
    private static final RenderTexture TEXTURE = new RenderTexture(AstralAddon.key("textures/effect/radiance_orb.png")) {};

    public static final EffectTemplate<VFXFacingParticle> TEMPLATE = new EffectTemplate<>(renderType(),
            true, position -> new VFXFacingParticle(position, TEXTURE));

    private final LivingEntity target;
    private final RandomSource random = RandomSource.create();
    private long lastContact;
    private long nextMoteTick;

    RadianceTargetMotes(LivingEntity target, long now) {
        this.target = target;
        this.lastContact = now;
        this.nextMoteTick = now;
    }

    private static RenderType renderType() {
        var state = RenderTypeBuilder.builder()
                .shader(ShadersAS.POSITION_COLOR_TEX_ALPHA_SHADER).blend(Blending.ADDITIVE_ALPHA)
                .disableDepthMask().disableCull().particleShaderTarget();
        state.vanillaBuilder().setTextureState(new RenderStateShard.TextureStateShard(TEXTURE.getKey(), true, false));
        return RenderType.create(AstralAddon.key("radiance_target_mote").toString(), DefaultVertexFormat.PARTICLE,
                VertexFormat.Mode.QUADS, 16384, false, false, state.build());
    }

    boolean tracks(LivingEntity entity) {
        return target == entity;
    }

    void refresh(boolean focused, long now) {
        lastContact = now;
        if (now < nextMoteTick) return;
        emitMote(focused);
        nextMoteTick = now + (focused ? 9 : 12) + random.nextInt(3);
    }

    boolean expired(long now) {
        return now - lastContact > CONTACT_GRACE_TICKS;
    }

    private void emitMote(boolean focused) {
        double angle = random.nextDouble() * Math.TAU;
        double outwardX = Math.cos(angle);
        double outwardZ = Math.sin(angle);
        double radius = 0.30 + target.getBbWidth() * 0.33;
        double offset = radius * (0.48 + random.nextDouble() * 0.46);
        float height = target.getBbHeight();
        float launchHeight = height * (0.36F + random.nextFloat() * 0.16F);
        var start = new Vector3(target.position()).add(outwardX * offset, launchHeight, outwardZ * offset);
        float rise = 0.040F + random.nextFloat() * 0.025F;
        int lifetime = 10 + random.nextInt(5);
        ColorWrapper color = random.nextInt(4) == 0 ? ICE : SILVER;

        var mote = EffectHelper.of(TEMPLATE).spawn(start);
        mote.setMotion(Vector3.y(rise));
        mote.setScale(0.065F + random.nextFloat() * 0.034F)
                .color(FXColorFunction.constant(color))
                .setAlpha(focused ? 0.48F : 0.38F)
                .alpha((fx, alpha, partialTick) -> {
                    float life = (fx.getAge() + partialTick) / lifetime;
                    return alpha * ease(life / 0.18F) * ease((1F - life) / 0.27F);
                })
                .setMaxAge(lifetime);
    }

    private static float ease(float progress) {
        float t = Mth.clamp(progress, 0F, 1F);
        return t * t * (3F - 2F * t);
    }
}
