package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.gui.StellarShieldHud;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class StellarShieldHudMixin {
    @Unique
    private StellarShieldHud.Frame astraladdon$shieldFrame;

    @WrapMethod(method = "renderHearts")
    private void astraladdon$drawShield(GuiGraphics gui, Player player, int x, int y, int height, int regenerationIndex,
                                       float maxHealth, int health, int displayedHealth, int absorption,
                                       boolean highlight, Operation<Void> original) {
        var frame = StellarShieldHud.begin(player, maxHealth);
        astraladdon$shieldFrame = frame;
        try {
            boolean showHighlight = highlight && (frame == null || !frame.suppressesDamageBlink(health));
            original.call(gui, player, x, y, height, regenerationIndex, maxHealth,
                    health, displayedHealth, absorption, showHighlight);
        } finally {
            astraladdon$shieldFrame = null;
        }
        if (frame != null) frame.draw(gui);
    }

    @Inject(method = "renderHearts", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;renderHeart(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Gui$HeartType;IIZZZ)V",
            ordinal = 0))
    private void astraladdon$findShieldHeart(GuiGraphics gui, Player player, int x, int y, int height, int regenerationIndex,
                                        float maxHealth, int health, int displayedHealth, int absorption, boolean highlight,
                                        CallbackInfo callback, @Local(ordinal = 10) int heart) {
        if (astraladdon$shieldFrame != null) {
            // Use the row baseline so the glow stays still during regeneration and low-health animations.
            astraladdon$shieldFrame.beginHeart(heart, x + heart % 10 * 8, y - heart / 10 * height);
        }
    }

    @WrapOperation(method = "renderHeart", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void astraladdon$queueHeartSprite(GuiGraphics gui, ResourceLocation sprite, int x, int y, int width, int height,
                                            Operation<Void> original) {
        if (astraladdon$shieldFrame == null) {
            original.call(gui, sprite, x, y, width, height);
            return;
        }
        // Let vanilla calculate each sprite and position, then paint the hearts above the entire shield.
        astraladdon$shieldFrame.addSprite(() -> original.call(gui, sprite, x, y, width, height));
    }
}
