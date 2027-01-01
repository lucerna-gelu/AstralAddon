package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.lib.DamageTypesAA;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDamageEffects;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDisarm;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkRampage;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {KeyPerkDamageEffects.class, KeyPerkDisarm.class, KeyPerkRampage.class}, remap = false)
public abstract class MixinKeyPerkCombat {

    @Inject(method = {"onAttacked", "onPostHit"}, at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipBurnHit(LivingDamageEvent.Post event, CallbackInfo ci) {
        if (event.getSource().is(DamageTypesAA.STARFIRE)) {
            ci.cancel();
        }
    }
}
