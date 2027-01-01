package com.fly.astraladdon.mixin;

import hellfirepvp.astralsorcery.common.perk.tree.perk.socket.GemSocketPerk;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GemSocketPerk.Data.class, remap = false)
public interface AccessorGemSocketData {

    @Accessor("gemStack")
    ItemStack astraladdon$getGemStack();
}
