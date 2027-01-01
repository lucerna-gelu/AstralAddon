package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.gui.AstralShellGuiEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen {

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V"))
    private void astraladdon$wrapContainerSlotRender(AbstractContainerScreen<?> instance, GuiGraphics gui, Slot slot,
                                                     Operation<Void> original) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            original.call(instance, gui, slot);
            return;
        }
        EquipmentSlot virtualSlot = AstralShellGuiEffects.virtualArmorSlot(player, slot);
        if (virtualSlot != null) {
            AstralShellGuiEffects.drawVirtualArmorSlot(gui, virtualSlot, slot.x, slot.y);
            return;
        }
        boolean blessed = AstralShellGuiEffects.isBlessedSlot(player, slot);
        int seed = slot.getSlotIndex() * 17 + 5;
        if (blessed) {
            AstralShellGuiEffects.drawUnderGlow(gui, slot.x, slot.y, seed, 1.0F);
        }
        original.call(instance, gui, slot);
        if (blessed) {
            AstralShellGuiEffects.drawOverParticles(gui, slot.x, slot.y, seed, 260);
        }
    }
}
