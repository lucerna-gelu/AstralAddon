package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.List;

public final class StarblessedAnkhItem extends Item {
    public StarblessedAnkhItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(Player player) {
        if (player == null) return false;
        var inventoryOpt = CuriosApi.getCuriosInventory(player);
        if (inventoryOpt.isEmpty()) return false;
        var handlerOpt = inventoryOpt.get().getStacksHandler("necklace");
        if (handlerOpt.isEmpty()) return false;
        var stacks = handlerOpt.get().getStacks();
        for (int i = 0, slots = stacks.getSlots(); i < slots; i++) {
            if (stacks.getStackInSlot(i).is(ItemsAA.STARBLESSED_ANKH)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isActive(Player player) {
        return player != null && player.isAlive() && !player.isSpectator()
                && StellarMana.canUseEquipment(player) && isEquipped(player);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.starblessed_ankh.purify").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.starblessed_ankh.freedom").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.starblessed_ankh.satiety").withStyle(ChatFormatting.AQUA));
    }
}
