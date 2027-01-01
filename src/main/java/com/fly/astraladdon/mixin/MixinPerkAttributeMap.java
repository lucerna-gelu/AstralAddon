package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.modifier.PerkAttributeModifier;
import hellfirepvp.astralsorcery.common.perk.source.ModifierSource;
import hellfirepvp.astralsorcery.common.perk.type.base.PerkAttributeType;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(value = PerkAttributeMap.class, remap = false)
public abstract class MixinPerkAttributeMap implements BladePlayerBonuses.PerkView {

    @Unique private final Set<PerkAttributeModifier> astraladdon$held = new HashSet<>();
    @Unique private PerkAttributeMap astraladdon$filtered;

    @Inject(method = "applyModifier", at = @At("RETURN"))
    private void astraladdon$added(Player player, PerkAttributeModifier modifier, ModifierSource source,
                                   CallbackInfoReturnable<Collection<PerkAttributeModifier>> result) {
        this.astraladdon$filtered = null;
        if (source instanceof AccessorEquipmentModifierSource equipment
                && equipment.astraladdon$getSlot().getType() == EquipmentSlot.Type.HAND) {
            this.astraladdon$held.addAll(result.getReturnValue());
        }
    }

    @Inject(method = "removeModifier", at = @At("RETURN"))
    private void astraladdon$removed(Player player, PerkAttributeModifier modifier, ModifierSource source,
                                     CallbackInfoReturnable<Collection<PerkAttributeModifier>> result) {
        this.astraladdon$filtered = null;
        this.astraladdon$held.removeAll(result.getReturnValue());
    }

    @Override
    public PerkAttributeMap astraladdon$withoutHands() {
        if (this.astraladdon$held.isEmpty()) return MiscUtil.cast(this);
        if (this.astraladdon$filtered == null) {
            // Copy lists only when equipment changes; never reapply modifiers to the real player.
            this.astraladdon$filtered = AccessorPerkAttributeMap.astraladdon$create(LogicalSide.SERVER);
            AccessorPerkAttributeMap filteredAccessor = MiscUtil.cast(this.astraladdon$filtered);
            AccessorPerkAttributeMap selfAccessor = MiscUtil.cast(this);
            Map<PerkAttributeType, List<PerkAttributeModifier>> copy = filteredAccessor.astraladdon$modifiers();
            selfAccessor.astraladdon$modifiers().forEach((type, list) -> {
                List<PerkAttributeModifier> filtered = new ArrayList<>(list);
                filtered.removeAll(this.astraladdon$held);
                if (!filtered.isEmpty()) {
                    copy.put(type, filtered);
                }
            });
        }
        return this.astraladdon$filtered;
    }
}
