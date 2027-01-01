package com.fly.astraladdon.common.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import javax.annotation.Nullable;
import java.util.Optional;

public class CuriosHelperAA {

    public static boolean isEquipped(@Nullable LivingEntity entity, String slotId, Item item) {
        return !findEquipped(entity, slotId, item).isEmpty();
    }

    public static ItemStack findEquipped(@Nullable LivingEntity entity, String slotId, Item item) {
        if (entity == null) return ItemStack.EMPTY;
        Optional<ICuriosItemHandler> inventoryOpt = CuriosApi.getCuriosInventory(entity);
        if (inventoryOpt.isEmpty()) return ItemStack.EMPTY;
        Optional<ICurioStacksHandler> handlerOpt = inventoryOpt.get().getStacksHandler(slotId);
        if (handlerOpt.isEmpty()) return ItemStack.EMPTY;
        IDynamicStackHandler stacks = handlerOpt.get().getStacks();
        int slots = stacks.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack stack = stacks.getStackInSlot(i);
            if (stack.is(item)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
