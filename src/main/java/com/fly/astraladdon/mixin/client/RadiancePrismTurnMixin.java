package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.event.handler.RadiancePrismInputHandler;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(MouseHandler.class)
abstract class RadiancePrismTurnMixin {
    @ModifyArgs(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void astraladdon$slowPrismAim(Args args, double movementTime) {
        var player = Minecraft.getInstance().player;
        if (!RadiancePrismInputHandler.channeling(player)) return;
        boolean focused = player.getTicksUsingItem() >= RadianceBeamPath.CHARGE_TICKS;
        double scale = focused ? 0.30 : 0.54;
        double limit = Mth.clamp(movementTime, 0, 0.05) * (focused ? 80 : 160) / 0.15;
        args.set(0, Mth.clamp(args.<Double>get(0) * scale, -limit, limit));
        args.set(1, Mth.clamp(args.<Double>get(1) * scale, -limit * 0.8, limit * 0.8));
    }
}
