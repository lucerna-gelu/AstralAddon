package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CuriosHelperAA;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

public class AstralShellItem extends Item implements ICurioItem {

    public static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    public static final double DURABILITY_PER_GLIMMER = 5.0D;

    public AstralShellItem(Properties properties) {
        super(properties);
    }

    public static boolean isEquipped(Player player) {
        return CuriosHelperAA.isEquipped(player, "charm", ItemsAA.ASTRAL_SHELL.get());
    }

    public static double armorBonus(EquipmentSlot slot) {
        double base = switch (slot) {
            case HEAD -> 2.0D;
            case CHEST -> 6.0D;
            case LEGS -> 5.0D;
            case FEET -> 2.0D;
            default -> 0.0D;
        };
        return base * ModConfigAA.astralShellVirtualArmorMultiplier();
    }

    public static double toughnessBonus(EquipmentSlot slot) {
        double base = switch (slot) {
            case HEAD, CHEST, LEGS, FEET -> 2.0D;
            default -> 0.0D;
        };
        return base * ModConfigAA.astralShellVirtualArmorMultiplier();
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
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player
                && !prevStack.is(ItemsAA.ASTRAL_SHELL)
                && player.isAlive() && player.tickCount > 2) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9D, player.getZ(),
                    SoundsAA.ASTRAL_SHELL_EQUIP, SoundSource.PLAYERS, 0.72F, 1.0F);
        }
    }

    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        if (slotContext.entity() instanceof ServerPlayer player
                && !newStack.is(ItemsAA.ASTRAL_SHELL)
                && player.isAlive() && player.tickCount > 2) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9D, player.getZ(),
                    SoundsAA.ASTRAL_SHELL_ARMOR_RELEASE, SoundSource.PLAYERS, 0.72F, 0.95F);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.astraladdon.astral_shell.armor").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.astral_shell.bonus").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.astraladdon.astral_shell.repair").withStyle(ChatFormatting.AQUA));
    }
}
