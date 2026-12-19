package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.List;

public final class CelestialMantleItem extends Item {
    public CelestialMantleItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(ServerPlayer player) {
        var inventoryOpt = CuriosApi.getCuriosInventory(player);
        if (inventoryOpt.isEmpty()) return false;
        var handlerOpt = inventoryOpt.get().getStacksHandler("back");
        if (handlerOpt.isEmpty()) return false;
        var stacks = handlerOpt.get().getStacks();
        for (int i = 0, slots = stacks.getSlots(); i < slots; i++) {
            if (stacks.getStackInSlot(i).is(ItemsAA.CELESTIAL_MANTLE)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.celestial_mantle.shield").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.celestial_mantle.guard").withStyle(ChatFormatting.AQUA));
    }
}
