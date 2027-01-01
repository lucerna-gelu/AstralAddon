package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import hellfirepvp.astralsorcery.common.item.DynamismGemItem;
import hellfirepvp.astralsorcery.common.perk.tree.perk.socket.GemSocketItem;
import hellfirepvp.astralsorcery.common.perk.tree.perk.socket.GemSocketPerk;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = DynamismGemItem.class, remap = false)
public abstract class MixinDynamismGemItem implements GemSocketItem {

    @Inject(method = "inventoryTick", at = @At("TAIL"))
    private void astraladdon$initializeExistingGem(ItemStack stack, Level level, Entity entity, int slot,
                                                   boolean selected, CallbackInfo ci) {
        if (level instanceof ServerLevel) {
            BladeAttunementPerks.rollGem(stack);
        }
    }

    @Override
    public <T extends GemSocketPerk> void addTooltip(ItemStack stack, T perk, List<MutableComponent> tooltip) {
        int slots = BladeAttunementPerks.slots(stack);
        if (slots > 0) {
            tooltip.add(BladeAttunementPerks.slotTooltip(slots));
        }
    }
}
