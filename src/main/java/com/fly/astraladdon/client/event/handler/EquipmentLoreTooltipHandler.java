package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.ModConfigAA;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Appends understated poetic epigraphs ({@code item.astraladdon.<id>.lore.<n>}) at the bottom of
 * equipment tooltips using one consistent muted-slate italic style across the mod.
 * Automatically discovers and caches lore keys per item from the active language table.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class EquipmentLoreTooltipHandler {
    private static final Style LORE_STYLE = Style.EMPTY.withColor(0x858D9E).withItalic(true);
    private static final String[] NONE = new String[0];
    private static final int MAX_LORE_LINES = 8;

    private static final Map<Item, String[]> OVERRIDES = new IdentityHashMap<>();
    private static final Map<Item, String[]> CACHE = new IdentityHashMap<>();

    private EquipmentLoreTooltipHandler() {}

    /** Registers explicit lore translation keys for an item (takes precedence over auto-discovery). */
    public static void register(Item item, String... keys) {
        if (item != null && keys != null) {
            OVERRIDES.put(item, keys.clone());
            CACHE.remove(item);
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!ModConfigAA.enableEquipmentLore()) return;
        ItemStack stack = event.getItemStack();
        String[] keys = loreKeys(stack.getItem());
        if (keys.length == 0) return;
        List<Component> lines = event.getToolTip();
        lines.add(Component.empty());
        for (String key : keys) {
            lines.add(Component.translatable(key).withStyle(LORE_STYLE));
        }
    }

    private static String[] loreKeys(Item item) {
        String[] explicit = OVERRIDES.get(item);
        if (explicit != null) return explicit;
        return CACHE.computeIfAbsent(item, EquipmentLoreTooltipHandler::discoverKeys);
    }

    private static String[] discoverKeys(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (!AstralAddon.MODID.equals(id.getNamespace())) return NONE;
        String prefix = "item." + id.getNamespace() + "." + id.getPath() + ".lore.";
        if (!I18n.exists(prefix + 0)) return NONE;
        List<String> found = new ArrayList<>(3);
        for (int i = 0; i < MAX_LORE_LINES; i++) {
            String key = prefix + i;
            if (!I18n.exists(key)) break;
            found.add(key);
        }
        return found.isEmpty() ? NONE : found.toArray(String[]::new);
    }
}
