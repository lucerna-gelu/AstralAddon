package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

public class LibraItem extends Item {

    public LibraItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !LibraCombat.canUse(player)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (!LibraCombat.beginGrandChannel(serverPlayer)) {
                return InteractionResultHolder.fail(stack);
            }
        } else if (!StellarManaHandler.hasStars(player, LibraCombat.grandStarCost())) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof ServerPlayer player) {
            LibraCombat.tickGrandChannel(player);
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int remaining) {
        if (entity instanceof ServerPlayer player) {
            LibraCombat.endGrandChannel(player);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity holder) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.libra.weigh")
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.libra.judge_single")
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.libra.judge_area")
                .withStyle(ChatFormatting.AQUA));
    }
}
