package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

public final class AstralShellItem extends Item implements ICurioItem {
    public static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    public static final double DURABILITY_PER_GLIMMER = 5.0;

    public AstralShellItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(Player player) {
        if (player == null) return false;
        var inventoryOpt = CuriosApi.getCuriosInventory(player);
        if (inventoryOpt.isEmpty()) return false;
        var handlerOpt = inventoryOpt.get().getStacksHandler("charm");
        if (handlerOpt.isEmpty()) return false;
        var stacks = handlerOpt.get().getStacks();
        for (int i = 0, slots = stacks.getSlots(); i < slots; i++) {
            if (stacks.getStackInSlot(i).is(ItemsAA.ASTRAL_SHELL)) {
                return true;
            }
        }
        return false;
    }

    public static double armorBonus(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> 2.0;
            case CHEST -> 6.0;
            case LEGS -> 5.0;
            case FEET -> 2.0;
            default -> 0.0;
        };
    }

    public static double toughnessBonus(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD, CHEST, LEGS, FEET -> 2.0;
            default -> 0.0;
        };
    }

    public static String virtualKey(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "helmet";
            case CHEST -> "chestplate";
            case LEGS -> "leggings";
            case FEET -> "boots";
            default -> "chestplate";
        };
    }

    @Override
    public ICurio.SoundInfo getEquipSound(SlotContext slotContext, ItemStack stack) {
        return SoundsAA.ENABLED
                ? new ICurio.SoundInfo(SoundsAA.ASTRAL_SHELL_EQUIP.get(), 0.74F, 1.0F)
                : ICurioItem.super.getEquipSound(slotContext, stack);
    }

    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player
                && !newStack.is(ItemsAA.ASTRAL_SHELL)
                && player.isAlive() && player.tickCount > 2) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9, player.getZ(),
                    SoundsAA.ASTRAL_SHELL_ARMOR_RELEASE, SoundSource.PLAYERS, 0.72F, 0.95F);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.astral_shell.armor").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.astral_shell.repair").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.astral_shell.durability").withStyle(ChatFormatting.AQUA));
    }
}
