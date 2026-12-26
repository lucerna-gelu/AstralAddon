package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.StarfieldTooltipText;
import com.fly.astraladdon.common.lib.ItemsAA;
import hellfirepvp.astralsorcery.common.lib.constants.ColorsAS;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class EquipmentNameTooltipHandler {
    private EquipmentNameTooltipHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        var lines = event.getToolTip();
        if (lines.isEmpty()) return;

        ItemStack stack = event.getItemStack();
        Component title = lines.getFirst();
        if (stack.is(ItemsAA.LIBRA) || stack.is(ItemsAA.GUIDING_STAR)) {
            lines.set(0, StarfieldTooltipText.markDivine(title));
        } else if (stack.is(ItemsAA.ASTRAL_SHELL) || stack.is(ItemsAA.RAINY_SEASON) || stack.is(ItemsAA.RADIANCE_PRISM)
                || stack.is(ItemsAA.CELESTIAL_MANTLE) || stack.is(ItemsAA.ASTRAL_BLADE)
                || stack.is(ItemsAA.WHERE_STARS_RETURN) || stack.is(ItemsAA.STARBLESSED_ANKH)) {
            lines.set(0, StarfieldTooltipText.mark(title));
        } else if (stack.is(ItemsAA.NIGHT_HUNTER_CROWN) || stack.is(ItemsAA.BOTTLED_STARS)) {
            lines.set(0, title.copy().withColor(ColorsAS.RARITY_RELIC.getColor() & 0xFFFFFF));
        }
    }
}
