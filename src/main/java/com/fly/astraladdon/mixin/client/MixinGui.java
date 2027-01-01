package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.event.handler.EquipmentNameTooltipHandler;
import com.fly.astraladdon.client.gui.AstralShellGuiEffects;
import com.fly.astraladdon.client.gui.StellarShieldHud;
import com.fly.astraladdon.client.render.StarfieldTooltipText;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class MixinGui {

    @Shadow private ItemStack lastToolHighlight;

    @Unique private StellarShieldHud.Frame astraladdon$shieldFrame;

    @Inject(method = "renderSlot", at = @At("HEAD"))
    private void astraladdon$renderHotbarUnderGlow(GuiGraphics gui, int x, int y, DeltaTracker delta,
                                                   Player player, ItemStack stack, int seed, CallbackInfo ci) {
        if (AstralShellGuiEffects.isBlessedHotbarStack(player, stack)) {
            AstralShellGuiEffects.drawUnderGlow(gui, x, y, seed * 19 + 3, 0.9F);
        }
    }

    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void astraladdon$renderHotbarOverParticles(GuiGraphics gui, int x, int y, DeltaTracker delta,
                                                       Player player, ItemStack stack, int seed, CallbackInfo ci) {
        if (AstralShellGuiEffects.isBlessedHotbarStack(player, stack)) {
            AstralShellGuiEffects.drawOverParticles(gui, x, y, seed * 19 + 3, 210);
        }
    }

    @WrapOperation(method = "renderSelectedItemName(Lnet/minecraft/client/gui/GuiGraphics;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawStringWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)I"))
    private int astraladdon$selected(GuiGraphics gui, Font font, Component title, int x, int y, int width,
                                     int color, Operation<Integer> original) {
        Component styled = EquipmentNameTooltipHandler.styleName(this.lastToolHighlight, title);
        if (styled == title || styled.getStyle().getInsertion() == null) {
            return original.call(gui, font, styled, x, y, width, color);
        }
        int backdrop = Minecraft.getInstance().options.getBackgroundColor(0F);
        if (backdrop != 0) {
            gui.fill(x - 2, y - 2, x + width + 2, y + 11, FastColor.ARGB32.multiply(backdrop, color));
        }
        gui.flush();
        float[] old = RenderSystem.getShaderColor().clone();
        try {
            gui.setColor(old[0], old[1], old[2], old[3] * (color >>> 24) / 255F);
            if (StarfieldTooltipText.render(styled.getVisualOrderText(), font, x, y,
                    gui.pose().last().pose(), gui.bufferSource())) {
                return x + width;
            }
        } finally {
            gui.flush();
            gui.setColor(old[0], old[1], old[2], old[3]);
        }
        return gui.drawString(font, styled, x, y, color, true);
    }

    @WrapMethod(method = "renderHearts")
    private void astraladdon$drawShield(GuiGraphics gui, Player player, int x, int y, int height, int regenerationIndex,
                                        float maxHealth, int health, int displayedHealth, int absorption,
                                        boolean highlight, Operation<Void> original) {
        StellarShieldHud.Frame frame = StellarShieldHud.begin(player, maxHealth);
        this.astraladdon$shieldFrame = frame;
        try {
            boolean showHighlight = highlight && (frame == null || !frame.suppressesDamageBlink(health));
            original.call(gui, player, x, y, height, regenerationIndex, maxHealth,
                    health, displayedHealth, absorption, showHighlight);
        } finally {
            this.astraladdon$shieldFrame = null;
        }
        if (frame != null) {
            frame.draw(gui);
        }
    }

    @Inject(method = "renderHearts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderHeart(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Gui$HeartType;IIZZZ)V",
            ordinal = 0))
    private void astraladdon$findShieldHeart(GuiGraphics gui, Player player, int x, int y, int height, int regenerationIndex,
                                             float maxHealth, int health, int displayedHealth, int absorption, boolean highlight,
                                             CallbackInfo callback, @Local(ordinal = 10) int heart) {
        if (this.astraladdon$shieldFrame != null) {
            // Use the row baseline so the glow stays still during regeneration and low-health animations.
            this.astraladdon$shieldFrame.beginHeart(heart, x + heart % 10 * 8, y - heart / 10 * height);
        }
    }

    @WrapOperation(method = "renderHeart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void astraladdon$queueHeartSprite(GuiGraphics gui, ResourceLocation sprite, int x, int y, int width, int height,
                                              Operation<Void> original) {
        if (this.astraladdon$shieldFrame == null) {
            original.call(gui, sprite, x, y, width, height);
            return;
        }
        // Let vanilla calculate each sprite and position, then paint the hearts above the entire shield.
        this.astraladdon$shieldFrame.addSprite(() -> original.call(gui, sprite, x, y, width, height));
    }
}
