package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Appends understated poetic epigraphs (item.astraladdon.&lt;id&gt;.lore.&lt;n&gt;) at the bottom of
 * equipment tooltips using one consistent muted-slate italic style across the mod.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class EquipmentLoreTooltipHandler {
    private static final Style LORE_STYLE = Style.EMPTY.withColor(0x858D9E).withItalic(true);

    private EquipmentLoreTooltipHandler() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String[] keys = loreKeys(stack.getItem());
        if (keys == null) return;
        List<Component> lines = event.getToolTip();
        lines.add(Component.empty());
        for (String key : keys) {
            lines.add(Component.translatable(key).withStyle(LORE_STYLE));
        }
    }

    private static String[] loreKeys(Item item) {
        if (item == ItemsAA.ASTRAL_BLADE.get()) {
            return new String[]{
                    "item.astraladdon.astral_blade.lore.0",
                    "item.astraladdon.astral_blade.lore.1"
            };
        }
        if (item == ItemsAA.WHERE_STARS_RETURN.get()) {
            return new String[]{
                    "item.astraladdon.where_stars_return.lore.0"
            };
        }
        if (item == ItemsAA.STARBLESSED_ANKH.get()) {
            return new String[]{
                    "item.astraladdon.starblessed_ankh.lore.0"
            };
        }
        if (item == ItemsAA.RAINY_SEASON.get()) {
            return new String[]{
                    "item.astraladdon.rainy_season.lore.0",
                    "item.astraladdon.rainy_season.lore.1"
            };
        }
        if (item == ItemsAA.RADIANCE_PRISM.get()) {
            return new String[]{
                    "item.astraladdon.radiance_prism.lore.0",
                    "item.astraladdon.radiance_prism.lore.1"
            };
        }
        if (item == ItemsAA.NIGHT_HUNTER_CROWN.get()) {
            return new String[]{
                    "item.astraladdon.night_hunter_crown.lore.0",
                    "item.astraladdon.night_hunter_crown.lore.1",
                    "item.astraladdon.night_hunter_crown.lore.2"
            };
        }
        if (item == ItemsAA.ASTRAL_SHELL.get()) {
            return new String[]{
                    "item.astraladdon.astral_shell.lore.0"
            };
        }
        if (item == ItemsAA.BOTTLED_STARS.get()) {
            return new String[]{
                    "item.astraladdon.bottled_stars.lore.0"
            };
        }
        if (item == ItemsAA.LIBRA.get()) {
            return new String[]{
                    "item.astraladdon.libra.lore.0"
            };
        }
        return null;
    }
}
