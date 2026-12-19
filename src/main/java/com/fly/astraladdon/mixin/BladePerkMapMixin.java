package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.modifier.PerkAttributeModifier;
import hellfirepvp.astralsorcery.common.perk.source.ModifierSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.LogicalSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@Mixin(value = PerkAttributeMap.class, remap = false)
abstract class BladePerkMapMixin implements BladePlayerBonuses.PerkView {
    @Unique private final Set<PerkAttributeModifier> astraladdon$held = new HashSet<>();
    @Unique private PerkAttributeMap astraladdon$filtered;

    // Track the actual converted modifiers before AS merges them into vanilla attributes.
    @Inject(method = "applyModifier", at = @At("RETURN"))
    private void astraladdon$added(Player player, PerkAttributeModifier modifier, ModifierSource source,
                                   CallbackInfoReturnable<Collection<PerkAttributeModifier>> result) {
        astraladdon$filtered = null;
        if (source instanceof BladeEquipmentSourceAccessor equipment
                && equipment.astraladdon$getSlot().getType() == EquipmentSlot.Type.HAND) {
            astraladdon$held.addAll(result.getReturnValue());
        }
    }

    @Inject(method = "removeModifier", at = @At("RETURN"))
    private void astraladdon$removed(Player player, PerkAttributeModifier modifier, ModifierSource source,
                                     CallbackInfoReturnable<Collection<PerkAttributeModifier>> result) {
        astraladdon$filtered = null;
        astraladdon$held.removeAll(result.getReturnValue());
    }

    @Override
    public PerkAttributeMap astraladdon$withoutHands() {
        if (astraladdon$held.isEmpty()) return (PerkAttributeMap) (Object) this;
        if (astraladdon$filtered == null) {
            // Copy lists only when equipment changes. Never reapply modifiers to the real player.
            astraladdon$filtered = BladePerkMapAccessor.astraladdon$create(LogicalSide.SERVER);
            var copy = ((BladePerkMapAccessor) astraladdon$filtered).astraladdon$modifiers();
            ((BladePerkMapAccessor) this).astraladdon$modifiers().forEach((type, list) -> {
                var filtered = new ArrayList<>(list);
                filtered.removeAll(astraladdon$held);
                if (!filtered.isEmpty()) copy.put(type, filtered);
            });
        }
        return astraladdon$filtered;
    }
}
