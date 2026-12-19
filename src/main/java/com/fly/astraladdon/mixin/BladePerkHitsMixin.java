package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDamageArmor;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDamageEffects;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkDisarm;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkRampage;
import hellfirepvp.astralsorcery.common.perk.tree.perk.key.KeyPerkRangeAreaOfEffect;
import hellfirepvp.astralsorcery.common.perk.tree.perk.root.RootPerkDiscidia;
import hellfirepvp.astralsorcery.common.perk.type.AttributeTypePierceArmor;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Keep the owner on the damage source for loot, kills and passive damage modifiers.
@Mixin(value = {KeyPerkDamageEffects.class, KeyPerkDisarm.class, KeyPerkRampage.class}, remap = false)
abstract class BladePerkHitsMixin {
    @Inject(method = {"onAttacked", "onPostHit"}, at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipBurnHit(LivingDamageEvent.Post event, CallbackInfo ci) {
        if (event.getSource().is(DamageTypesAA.STARFIRE)) ci.cancel();
    }
}

@Mixin(value = {KeyPerkDamageArmor.class, RootPerkDiscidia.class}, remap = false)
abstract class BladePerkAttackMixin {
    @Inject(method = {"onDamage", "onAttack"}, at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipBurnAttack(LivingIncomingDamageEvent event, CallbackInfo ci) {
        if (event.getSource().is(DamageTypesAA.STARFIRE)) ci.cancel();
    }
}

// AS treats every indirect source as a ranged sweep, even without the projectile tag.
@Mixin(value = KeyPerkRangeAreaOfEffect.class, remap = false)
abstract class BladeRangedSweepMixin {
    @Inject(method = "onDamage", at = @At("HEAD"), cancellable = true)
    private void astraladdon$skipRangedSweep(LivingDamageEvent.Pre event, CallbackInfo ci) {
        if (event.getSource().getDirectEntity() instanceof AstralBladeEntity
                || event.getSource().is(DamageTypesAA.STARFIRE)) ci.cancel();
    }
}

@Mixin(value = AttributeTypePierceArmor.class, remap = false)
abstract class BladeArmorPierceMixin {
    @ModifyExpressionValue(method = "onLivingDamage", at = @At(value = "INVOKE",
            target = "Lhellfirepvp/astralsorcery/common/perk/PerkManager;getOrCreateAttributes(Lnet/minecraft/world/entity/player/Player;)Lhellfirepvp/astralsorcery/common/perk/PerkAttributeMap;"))
    private PerkAttributeMap astraladdon$excludeHeldPierce(PerkAttributeMap map, LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof AstralBladeEntity || event.getSource().is(DamageTypesAA.STARFIRE)) {
            return ((BladePlayerBonuses.PerkView) map).astraladdon$withoutHands();
        }
        return map;
    }
}
