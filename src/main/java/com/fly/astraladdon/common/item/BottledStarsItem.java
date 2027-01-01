package com.fly.astraladdon.common.item;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

public class BottledStarsItem extends Item {

    public static final int MAX_VISIBLE_STARS = 10;
    public static final int PREVIEW_STARS = 5;
    public static final ResourceLocation STARS_PROPERTY = AstralAddon.key("revival_stars");

    private static final String TOME_ICON = "astraladdon:tome_icon";

    public BottledStarsItem(Properties properties) {
        super(properties);
    }

    public static ItemStack tomeIcon() {
        ItemStack stack = ItemsAA.BOTTLED_STARS.toStack();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TOME_ICON, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static boolean isTomeIcon(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(TOME_ICON);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.bottled_stars.protect")
                .withStyle(ChatFormatting.AQUA));
    }
}
