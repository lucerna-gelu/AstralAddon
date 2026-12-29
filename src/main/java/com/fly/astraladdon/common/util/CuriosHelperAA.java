package com.fly.astraladdon.common.util;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;

/**
 * Shared Curios lookup helpers for AstralAddon curios.
 */
public final class CuriosHelperAA {
    private CuriosHelperAA() {}

    public static boolean isEquipped(@Nullable LivingEntity entity, String slotId, Item item) {
        return !findEquipped(entity, slotId, item).isEmpty();
    }

    public static ItemStack findEquipped(@Nullable LivingEntity entity, String slotId, Item item) {
        if (entity == null) return ItemStack.EMPTY;
        var inventoryOpt = CuriosApi.getCuriosInventory(entity);
        if (inventoryOpt.isEmpty()) return ItemStack.EMPTY;
        var handlerOpt = inventoryOpt.get().getStacksHandler(slotId);
        if (handlerOpt.isEmpty()) return ItemStack.EMPTY;
        var stacks = handlerOpt.get().getStacks();
        for (int i = 0, slots = stacks.getSlots(); i < slots; i++) {
            ItemStack stack = stacks.getStackInSlot(i);
            if (stack.is(item)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
