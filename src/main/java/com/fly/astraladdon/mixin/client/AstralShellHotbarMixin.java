package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.gui.AstralShellGuiEffects;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class AstralShellHotbarMixin {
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
}
