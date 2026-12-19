package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.gui.AstralShellGuiEffects;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.fly.astraladdon.common.item.AstralShellItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Appends temporary light-blue armor & toughness attribute lines to currently equipped armor
 * while the player wears the Astral Shell curio.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class AstralShellTooltipHandler {
    private static final String ARMOR_KEY = "attribute.name.generic.armor";
    private static final String TOUGHNESS_KEY = "attribute.name.generic.armor_toughness";
    private static final String KNOCKBACK_KEY = "attribute.name.generic.knockback_resistance";

    private AstralShellTooltipHandler() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onItemTooltip(ItemTooltipEvent event) {
        Player player = event.getEntity();
        if (player == null || !AstralShellItem.isEquipped(player)) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;

        EquipmentSlot armorSlot = AstralShellHandler.equippedArmorSlot(player, stack);
        if (armorSlot != null) {
            appendArmorBonuses(event.getToolTip(), player, armorSlot);
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || !screen.getMenu().getCarried().isEmpty()) return;
        var hovered = screen.getSlotUnderMouse();
        if (hovered == null || hovered.hasItem()) return;
        EquipmentSlot virtualSlot = AstralShellGuiEffects.virtualArmorSlot(player, hovered);
        if (virtualSlot != null) {
            event.getGuiGraphics().renderComponentTooltip(client.font,
                    AstralShellGuiEffects.virtualArmorTooltip(virtualSlot), event.getMouseX(), event.getMouseY());
        }
    }

    private static void appendArmorBonuses(List<Component> lines, Player player, EquipmentSlot slot) {
        AstralShellHandler.SlotBonus bonus = AstralShellHandler.slotBonus(player, slot);

        int lastAttrIndex = Math.max(findAttributeLine(lines, ARMOR_KEY),
                Math.max(findAttributeLine(lines, TOUGHNESS_KEY), findAttributeLine(lines, KNOCKBACK_KEY)));
        int insertAt;
        if (lastAttrIndex >= 0) {
            insertAt = lastAttrIndex + 1;
        } else {
            int headerIndex = findModifierHeader(lines, slot);
            if (headerIndex >= 0) {
                insertAt = headerIndex + 1;
            } else {
                lines.add(Component.empty());
                lines.add(Component.translatable(modifierHeaderKey(slot)).withStyle(ChatFormatting.GRAY));
                insertAt = lines.size();
            }
        }
        if (bonus.armor() > 1.0E-6) {
            lines.add(insertAt++, bonusLine(ARMOR_KEY, bonus.armor()));
        }
        if (bonus.toughness() > 1.0E-6) {
            lines.add(insertAt++, bonusLine(TOUGHNESS_KEY, bonus.toughness()));
        }
        if (bonus.knockbackResistance() > 1.0E-6) {
            // Vanilla displays knockback resistance scaled by 10 (0.1 -> +1).
            lines.add(insertAt, bonusLine(KNOCKBACK_KEY, bonus.knockbackResistance() * 10.0));
        }
    }

    private static Component bonusLine(String attrKey, double bonus) {
        return Component.translatable("attribute.modifier.plus.0",
                        AstralShellGuiEffects.formatStat(bonus),
                        Component.translatable(attrKey))
                .withStyle(ChatFormatting.AQUA);
    }

    private static int findAttributeLine(List<Component> lines, String attrKey) {
        for (int i = 0; i < lines.size(); i++) {
            if (containsTranslatableKey(lines.get(i), attrKey)) return i;
        }
        return -1;
    }

    private static int findModifierHeader(List<Component> lines, EquipmentSlot slot) {
        String key = modifierHeaderKey(slot);
        for (int i = 0; i < lines.size(); i++) {
            if (containsTranslatableKey(lines.get(i), key)) return i;
        }
        return -1;
    }

    private static String modifierHeaderKey(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "item.modifiers.head";
            case CHEST -> "item.modifiers.chest";
            case LEGS -> "item.modifiers.legs";
            case FEET -> "item.modifiers.feet";
            default -> "item.modifiers.chest";
        };
    }

    private static boolean containsTranslatableKey(Component component, String key) {
        if (component.getContents() instanceof TranslatableContents tc) {
            if (key.equals(tc.getKey())) return true;
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component child && containsTranslatableKey(child, key)) return true;
            }
        }
        for (Component sibling : component.getSiblings()) {
            if (containsTranslatableKey(sibling, key)) return true;
        }
        return false;
    }
}
