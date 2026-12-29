package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.util.CuriosHelperAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public final class StarblessedAnkhItem extends Item {
    public StarblessedAnkhItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(Player player) {
        return CuriosHelperAA.isEquipped(player, "necklace", ItemsAA.STARBLESSED_ANKH.get());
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
