package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.perk.source.provider.equipment.EquipmentModifierSource;
import hellfirepvp.astralsorcery.common.perk.source.provider.lumen.LumenBindingSource;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = {EquipmentModifierSource.class, LumenBindingSource.class}, remap = false)
public interface AccessorEquipmentModifierSource {

    @Accessor("slot")
    EquipmentSlot astraladdon$getSlot();
}
