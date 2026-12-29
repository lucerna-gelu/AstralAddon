package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.StarfieldTooltipText;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.item.AstralBladeItem;
import com.fly.astraladdon.common.lib.ItemsAA;
import hellfirepvp.astralsorcery.common.lib.constants.ColorsAS;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Applies chapter-matched title styling (Luminance starfield / Radiance divine / Relic tint)
 * across inventory, JEI, and Astral Tome item tooltips via an extensible item/predicate registry.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class EquipmentNameTooltipHandler {
    public enum TitleStyle {
        DIVINE,
        STARFIELD,
        RELIC
    }

    private record DynamicRule(Predicate<ItemStack> predicate, TitleStyle style) {}

    private static final Map<Item, TitleStyle> ITEM_STYLES = new IdentityHashMap<>();
    private static final List<DynamicRule> DYNAMIC_RULES = new CopyOnWriteArrayList<>();
    private static boolean defaultsRegistered;

    private EquipmentNameTooltipHandler() {}

    public static void register(Item item, TitleStyle style) {
        if (item != null && style != null) {
            ITEM_STYLES.put(item, style);
        }
    }

    public static void registerDynamic(Predicate<ItemStack> predicate, TitleStyle style) {
        if (predicate != null && style != null) {
            DYNAMIC_RULES.add(new DynamicRule(predicate, style));
        }
    }

    private static void ensureDefaults() {
        if (defaultsRegistered) return;
        defaultsRegistered = true;
        DYNAMIC_RULES.add(new DynamicRule(AstralBladeItem::crowned, TitleStyle.DIVINE));
        DYNAMIC_RULES.add(new DynamicRule(
                stack -> Sovereign.paper(stack) != null && Sovereign.crowned(Minecraft.getInstance().player),
                TitleStyle.DIVINE));

        // Radiance (辉耀) items — Dimmed Star (predecessor of Guiding Star) intentionally shares divine styling.
        ITEM_STYLES.putIfAbsent(ItemsAA.LIBRA.get(), TitleStyle.DIVINE);
        ITEM_STYLES.putIfAbsent(ItemsAA.GUIDING_STAR.get(), TitleStyle.DIVINE);

        // Luminance (明辉) items
        ITEM_STYLES.putIfAbsent(ItemsAA.ASTRAL_SHELL.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.RAINY_SEASON.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.RADIANCE_PRISM.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.CELESTIAL_MANTLE.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.ASTRAL_BLADE.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.WHERE_STARS_RETURN.get(), TitleStyle.STARFIELD);
        ITEM_STYLES.putIfAbsent(ItemsAA.STARBLESSED_ANKH.get(), TitleStyle.STARFIELD);

        // Resonance (共鸣) relic-tier items
        ITEM_STYLES.putIfAbsent(ItemsAA.NIGHT_HUNTER_CROWN.get(), TitleStyle.RELIC);
        ITEM_STYLES.putIfAbsent(ItemsAA.BOTTLED_STARS.get(), TitleStyle.RELIC);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        var lines = event.getToolTip();
        if (lines.isEmpty()) return;

        lines.set(0, styleName(event.getItemStack(), lines.getFirst()));
    }

    public static Component styleName(ItemStack stack, Component title) {
        if (!ModConfigAA.enableEquipmentTooltips()) return title;
        ensureDefaults();
        TitleStyle style = null;
        for (DynamicRule rule : DYNAMIC_RULES) {
            if (rule.predicate().test(stack)) {
                style = rule.style();
                break;
            }
        }
        if (style == null) {
            style = ITEM_STYLES.get(stack.getItem());
        }
        if (style == null) return title;
        return switch (style) {
            case DIVINE -> StarfieldTooltipText.markDivine(title);
            case STARFIELD -> StarfieldTooltipText.mark(title);
            case RELIC -> title.copy().withColor(ColorsAS.RARITY_RELIC.getColor() & 0xFFFFFF);
        };
    }
}
