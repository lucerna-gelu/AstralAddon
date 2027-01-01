package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.type.AttributeTypePierceArmor;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AttributeTypePierceArmor.class, remap = false)
public abstract class MixinAttributeTypePierceArmor {

    @ModifyExpressionValue(method = "onLivingDamage", at = @At(value = "INVOKE",
            target = "Lhellfirepvp/astralsorcery/common/perk/PerkManager;getOrCreateAttributes(Lnet/minecraft/world/entity/player/Player;)Lhellfirepvp/astralsorcery/common/perk/PerkAttributeMap;"))
    private PerkAttributeMap astraladdon$excludeHeldPierce(PerkAttributeMap map, LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof AstralBladeEntity || event.getSource().is(DamageTypesAA.STARFIRE)) {
            return ((BladePlayerBonuses.PerkView) map).astraladdon$withoutHands();
        }
        return map;
    }
}
