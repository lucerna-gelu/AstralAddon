package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.lib.DamageTypesAA;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDamageArmor;
import hellfirepvp.astralsorcery.common.perk.tree.perk.root.RootPerkDiscidia;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {KeyPerkDamageArmor.class, RootPerkDiscidia.class}, remap = false)
public abstract class MixinKeyPerkAttack {

    @Inject(method = {"onDamage", "onAttack"}, at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipBurnAttack(LivingIncomingDamageEvent event, CallbackInfo ci) {
        if (event.getSource().is(DamageTypesAA.STARFIRE)) {
            ci.cancel();
        }
    }
}
