package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.gui.StellarShieldHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "fuzs.overflowingbars.client.gui.BarOverlayRenderer", remap = false)
public abstract class MixinBarOverlayRenderer {

    @Inject(method = "renderHealthLevelBars", at = @At("RETURN"), require = 0)
    private static void astraladdon$drawShieldBadge(Minecraft client, GuiGraphics gui, int height, boolean allowCount,
                                                    CallbackInfo callback) {
        if (client.getCameraEntity() instanceof Player player) {
            StellarShieldHud.renderCompact(gui, player, gui.guiWidth() / 2 - 91, gui.guiHeight() - height, allowCount);
        }
    }
}
