package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.modifier.PerkAttributeModifier;
import hellfirepvp.astralsorcery.common.perk.type.base.PerkAttributeType;
import net.neoforged.fml.LogicalSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Map;

@Mixin(value = PerkAttributeMap.class, remap = false)
public interface AccessorPerkAttributeMap {

    @Invoker("<init>")
    static PerkAttributeMap astraladdon$create(LogicalSide side) {
        throw new AssertionError();
    }

    @Accessor("modifiers")
    Map<PerkAttributeType, List<PerkAttributeModifier>> astraladdon$modifiers();
}
