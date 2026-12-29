package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.event.handler.EquipmentNameTooltipHandler;
import com.fly.astraladdon.client.render.StarfieldTooltipText;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
abstract class SelectedItemNameMixin {
    @Shadow private ItemStack lastToolHighlight;

    @WrapOperation(method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawStringWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)I"))
    private int astraladdon$selected(GuiGraphics gui, Font font, Component title, int x, int y, int width,
                                     int color, Operation<Integer> original) {
        Component styled = EquipmentNameTooltipHandler.styleName(lastToolHighlight, title);
        if (styled == title || styled.getStyle().getInsertion() == null)
            return original.call(gui, font, styled, x, y, width, color);
        int backdrop = Minecraft.getInstance().options.getBackgroundColor(0F);
        if (backdrop != 0) gui.fill(x - 2, y - 2, x + width + 2, y + 11, FastColor.ARGB32.multiply(backdrop, color));
        gui.flush();
        float[] old = RenderSystem.getShaderColor().clone();
        try {
            gui.setColor(old[0], old[1], old[2], old[3] * (color >>> 24) / 255F);
            if (StarfieldTooltipText.render(styled.getVisualOrderText(), font, x, y,
                    gui.pose().last().pose(), gui.bufferSource())) return x + width;
        } finally {
            gui.flush();
            gui.setColor(old[0], old[1], old[2], old[3]);
        }
        return gui.drawString(font, styled, x, y, color, true);
    }
}
