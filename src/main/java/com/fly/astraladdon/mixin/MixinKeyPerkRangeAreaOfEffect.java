package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkRangeAreaOfEffect;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyPerkRangeAreaOfEffect.class, remap = false)
public abstract class MixinKeyPerkRangeAreaOfEffect {

    @Inject(method = "onDamage", at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipRangedSweep(LivingDamageEvent.Pre event, CallbackInfo ci) {
        if (event.getSource().getDirectEntity() instanceof AstralBladeEntity
                || event.getSource().is(DamageTypesAA.STARFIRE)) {
            ci.cancel();
        }
    }
}
