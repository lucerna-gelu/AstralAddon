package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.DataComponentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CuriosHelperAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

public final class NightHunterCrownItem extends Item {
    public NightHunterCrownItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.night_hunter_crown.arrows").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.night_hunter_crown.switch_mode").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(isVolley(stack)
                ? "item.astraladdon.night_hunter_crown.volley_hint" : "item.astraladdon.night_hunter_crown.focus_hint")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack crown = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || player.isSpectator()) return InteractionResultHolder.pass(crown);
        if (!level.isClientSide()) {
            boolean volley = !isVolley(crown);
            crown.set(DataComponentsAA.NIGHT_HUNTER_VOLLEY, volley);
            player.displayClientMessage(Component.translatable(volley
                    ? "item.astraladdon.night_hunter_crown.volley" : "item.astraladdon.night_hunter_crown.focus"), true);
            if (player instanceof ServerPlayer serverPlayer) {
                SoundsAA.playPersonal(serverPlayer, SoundsAA.NIGHT_HUNTER_CROWN_MODE_SWITCH,
                        SoundSource.PLAYERS, 0.65F, volley ? 1.12F : 0.94F);
            }
        }
        return InteractionResultHolder.sidedSuccess(crown, level.isClientSide());
    }

    public static boolean isVolley(ItemStack crown) {
        return crown.getOrDefault(DataComponentsAA.NIGHT_HUNTER_VOLLEY, false);
    }

    public static ItemStack find(Player player) {
        ItemStack equipped = CuriosHelperAA.findEquipped(player, "head", ItemsAA.NIGHT_HUNTER_CROWN.get());
        if (!equipped.isEmpty()) return equipped;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ItemsAA.NIGHT_HUNTER_CROWN)) return stack;
        }
        return ItemStack.EMPTY;
    }
}
