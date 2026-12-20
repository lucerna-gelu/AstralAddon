package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.fly.astraladdon.common.item.AstralShellItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * Renders the luminous outline aura, rising starlight motes, and non-extractable virtual armor
 * icons/tooltips for items blessed by the Astral Shell curio.
 */
public final class AstralShellGuiEffects {
    private static final ResourceLocation SHIELD_TEXTURE = AstralAddon.key("textures/gui/star_shield.png");
    private static final ResourceLocation ICON_HELMET = AstralAddon.key("textures/gui/astral_shell/helmet.png");
    private static final ResourceLocation ICON_CHESTPLATE = AstralAddon.key("textures/gui/astral_shell/chestplate.png");
    private static final ResourceLocation ICON_LEGGINGS = AstralAddon.key("textures/gui/astral_shell/leggings.png");
    private static final ResourceLocation ICON_BOOTS = AstralAddon.key("textures/gui/astral_shell/boots.png");
    private static final DecimalFormat STAT_FORMAT = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private AstralShellGuiEffects() {}

    @Nullable
    public static EquipmentSlot armorSlotOf(Player player, Slot slot) {
        if (player == null || slot == null || !slot.isActive() || slot.container != player.getInventory()) return null;
        return switch (slot.getSlotIndex()) {
            case 36 -> EquipmentSlot.FEET;
            case 37 -> EquipmentSlot.LEGS;
            case 38 -> EquipmentSlot.CHEST;
            case 39 -> EquipmentSlot.HEAD;
            default -> null;
        };
    }

    @Nullable
    public static EquipmentSlot virtualArmorSlot(Player player, Slot slot) {
        if (player == null || slot == null || slot.hasItem()) return null;
        EquipmentSlot armor = armorSlotOf(player, slot);
        return armor != null && AstralShellHandler.hasActiveArmor(player) ? armor : null;
    }

    public static boolean isBlessedSlot(Player player, Slot slot) {
        if (player == null || slot == null || !slot.isActive() || !slot.hasItem()) {
            return false;
        }
        ItemStack stack = slot.getItem();
        boolean candidate = armorSlotOf(player, slot) != null;
        if (!candidate && slot.container == player.getInventory()) {
            int idx = slot.getSlotIndex();
            candidate = (idx == player.getInventory().selected || idx == 40) && stack.isDamageableItem();
        }
        if (!candidate) {
            candidate = AstralShellHandler.isBlessedItem(player, stack);
        }
        return candidate && AstralShellHandler.hasActiveArmor(player);
    }

    public static boolean isBlessedHotbarStack(Player player, ItemStack stack) {
        return player != null && AstralShellHandler.isBlessedHeld(player, stack) && AstralShellHandler.hasActiveArmor(player);
    }

    public static void drawVirtualArmorSlot(GuiGraphics gui, EquipmentSlot armorSlot, int x, int y) {
        int seed = 100 + armorSlot.ordinal() * 31;
        drawUnderGlow(gui, x, y, seed, 0.96F);

        var client = Minecraft.getInstance();
        float time = animTime(client);
        float pulse = 0.78F + 0.16F * Mth.sin(time * 0.095F + seed * 0.43F);

        gui.flush();
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.setColor(0.86F, 0.96F, 1.0F, pulse);
        gui.blit(virtualIcon(armorSlot), x, y, 0, 0, 16, 16, 16, 16);
        gui.setColor(1F, 1F, 1F, 1F);
        if (!wasBlend) RenderSystem.disableBlend();

        drawOverParticles(gui, x, y, seed, 260);
    }

    public static void drawUnderGlow(GuiGraphics gui, int x, int y, int seed, float intensity) {
        var client = Minecraft.getInstance();
        float time = animTime(client);
        float pulse = (0.80F + 0.20F * Mth.sin(time * 0.12F + seed * 0.57F)) * intensity;

        gui.flush();
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Soft luminous radial halo wrapping the 16x16 item silhouette (matching star_shield aesthetic).
        gui.setColor(0.74F, 0.93F, 1.0F, 0.70F * pulse);
        gui.blit(SHIELD_TEXTURE, x - 6, y - 6, 28, 28, 0, 0, 64, 64, 128, 64);
        gui.setColor(1F, 1F, 1F, 1F);

        // Crystalline outline frame hugging the item silhouette.
        int borderAlpha = Mth.clamp(Math.round(128 * pulse), 0, 255);
        int rim = (borderAlpha << 24) | 0x9CE0FF;
        gui.fill(x - 1, y - 1, x + 17, y, rim);
        gui.fill(x - 1, y + 16, x + 17, y + 17, rim);
        gui.fill(x - 1, y, x, y + 16, rim);
        gui.fill(x + 16, y, x + 17, y + 16, rim);

        // Traveling starlight glint along the top rim (inspired by lumen binding bar sheen).
        float sweep = (time * 0.05F + seed * 0.17F) % 1.0F;
        int glintX = x + Math.round(sweep * 12F);
        int glintAlpha = Mth.clamp(Math.round(190 * pulse * Mth.sin(sweep * Mth.PI)), 0, 255);
        int glint = (glintAlpha << 24) | 0xF0FAFF;
        gui.fill(glintX, y - 1, glintX + 4, y, glint);

        if (!wasBlend) RenderSystem.disableBlend();
    }

    public static void drawOverParticles(GuiGraphics gui, int x, int y, int seed, int zOffset) {
        var client = Minecraft.getInstance();
        float time = animTime(client);
        long now = client.level != null ? client.level.getGameTime() : 0L;
        float partial = client.getTimer().getGameTimeDeltaPartialTick(true);

        gui.flush();
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(0, 0, zOffset);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Four staggered starlight motes gently drifting upward from the item outline.
        for (int i = 0; i < 4; i++) {
            int period = 22 + Math.floorMod(seed * 11 + i * 7, 14);
            float travel = (Math.floorMod(now + seed * 7L + i * 11L, period) + partial) / (float) period;
            float alpha = Mth.sin(travel * Mth.PI) * (i < 2 ? 0.94F : 0.76F);
            if (alpha <= 0.02F) continue;

            float baseX = x + 2.0F + i * 3.8F + Mth.sin(seed + i * 2.1F) * 1.2F;
            float sway = Mth.sin(travel * Mth.TWO_PI + seed * 0.35F + i) * 1.6F;
            float px = baseX + sway;
            float py = y + 14.5F - travel * (16.0F + i * 3.0F);
            int size = i == 0 ? 6 : (i == 1 ? 5 : 4);

            boolean coreWhite = i % 2 == 0;
            gui.setColor(coreWhite ? 0.96F : 0.72F, coreWhite ? 0.99F : 0.92F, 1.0F, alpha);
            gui.blit(SHIELD_TEXTURE, Math.round(px - size * 0.5F), Math.round(py - size * 0.5F),
                    size, size, 64, 0, 64, 64, 128, 64);
        }

        // Corner sparkle pulsing near the upper edge.
        float sparkle = 0.5F + 0.5F * Mth.sin(time * 0.21F + seed * 1.1F);
        gui.setColor(0.95F, 0.98F, 1.0F, 0.58F * sparkle);
        gui.blit(SHIELD_TEXTURE, x + 11, y - 2, 5, 5, 64, 0, 64, 64, 128, 64);

        gui.setColor(1F, 1F, 1F, 1F);
        if (!wasBlend) RenderSystem.disableBlend();
        pose.popPose();
    }

    public static List<Component> virtualArmorTooltip(EquipmentSlot slot) {
        String key = AstralShellItem.virtualKey(slot);
        String modifierHeader = switch (slot) {
            case HEAD -> "item.modifiers.head";
            case CHEST -> "item.modifiers.chest";
            case LEGS -> "item.modifiers.legs";
            case FEET -> "item.modifiers.feet";
            default -> "item.modifiers.chest";
        };
        return List.of(
                Component.translatable("item.astraladdon.astral_shell.virtual." + key)
                        .withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC),
                Component.empty(),
                Component.translatable(modifierHeader).withStyle(ChatFormatting.GRAY),
                Component.translatable("attribute.modifier.plus.0",
                        formatStat(AstralShellItem.armorBonus(slot)),
                        Component.translatable("attribute.name.generic.armor")).withStyle(ChatFormatting.BLUE),
                Component.translatable("attribute.modifier.plus.0",
                        formatStat(AstralShellItem.toughnessBonus(slot)),
                        Component.translatable("attribute.name.generic.armor_toughness")).withStyle(ChatFormatting.BLUE)
        );
    }

    public static String formatStat(double value) {
        return STAT_FORMAT.format(value);
    }

    private static ResourceLocation virtualIcon(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ICON_HELMET;
            case CHEST -> ICON_CHESTPLATE;
            case LEGS -> ICON_LEGGINGS;
            case FEET -> ICON_BOOTS;
            default -> ICON_CHESTPLATE;
        };
    }

    private static float animTime(Minecraft client) {
        long tick = client.level != null ? client.level.getGameTime() % 24000L : 0L;
        return tick + client.getTimer().getGameTimeDeltaPartialTick(true);
    }
}
