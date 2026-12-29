package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.util.CuriosHelperAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public final class CelestialMantleItem extends Item {
    public CelestialMantleItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(ServerPlayer player) {
        return CuriosHelperAA.isEquipped(player, "back", ItemsAA.CELESTIAL_MANTLE.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.celestial_mantle.shield").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.celestial_mantle.guard").withStyle(ChatFormatting.AQUA));
    }
}
