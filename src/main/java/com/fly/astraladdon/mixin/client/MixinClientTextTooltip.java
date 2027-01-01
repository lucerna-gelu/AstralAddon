package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.render.StarfieldTooltipText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientTextTooltip.class)
public abstract class MixinClientTextTooltip {

    @Shadow @Final private FormattedCharSequence text;

    @Inject(method = "renderText", at = @At("HEAD"), cancellable = true)
    private void astraladdon$renderStarfieldTitle(Font font, int x, int y, Matrix4f pose,
                                                  MultiBufferSource.BufferSource buffers, CallbackInfo callback) {
        if (StarfieldTooltipText.render(this.text, font, x, y, pose, buffers)) {
            callback.cancel();
        }
    }
}
