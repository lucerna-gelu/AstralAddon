package com.fly.astraladdon.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface BladeLivingEntityAccessor {
    @Invoker("getLastHandItem")
    ItemStack astraladdon$getAppliedHandItem(EquipmentSlot slot);

    @Accessor("lastHurt")
    float astraladdon$getLastHurt();

    @Accessor("lastHurt")
    void astraladdon$setLastHurt(float amount);
}
