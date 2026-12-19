package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.entity.RadiancePrismCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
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

public final class RadiancePrismItem extends Item {
    public RadiancePrismItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !StellarMana.isUnlocked(player)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (!RadiancePrismCombat.beginChannel(serverPlayer)) {
                return InteractionResultHolder.fail(stack);
            }
        } else if (player.getExistingData(AttachmentsAA.STELLAR_MANA).orElse(StellarMana.INITIAL).mana()
                < RadiancePrismCombat.BEAM_COST) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (entity instanceof ServerPlayer player) {
            RadiancePrismCombat.channel(player, getUseDuration(stack, player) - remaining);
        }
    }

    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int remaining) {
        if (entity instanceof ServerPlayer player) RadiancePrismCombat.endChannel(player);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity holder) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.CUSTOM;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.radiance_prism.bolt")
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.radiance_prism.beam")
                .withStyle(ChatFormatting.AQUA));
    }
}
