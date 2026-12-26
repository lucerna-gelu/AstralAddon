package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.item.AstralBladeItem;
import com.fly.astraladdon.common.item.AstralShellItem;
import com.fly.astraladdon.common.item.BottledStarsItem;
import com.fly.astraladdon.common.item.CelestialMantleItem;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.item.LibraItem;
import com.fly.astraladdon.common.item.NightHunterCrownItem;
import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.item.StarlightArrowItem;
import com.fly.astraladdon.common.item.RadiancePrismItem;
import com.fly.astraladdon.common.item.RainySeasonItem;
import com.fly.astraladdon.common.item.StarlightCacheItem;
import com.fly.astraladdon.common.item.WhereStarsReturnItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ItemsAA {

    public static final DeferredRegister.Items ITEM_REGISTER = DeferredRegister.createItems(AstralAddon.MODID);

    public static final DeferredItem<AstralBladeItem> ASTRAL_BLADE = ITEM_REGISTER.registerItem(
            "astral_blade", AstralBladeItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<StarlightCacheItem> STARLIGHT_CACHE = ITEM_REGISTER.registerItem(
            "starlight_cache", StarlightCacheItem::new, new Item.Properties().stacksTo(64).fireResistant());

    public static final DeferredItem<BottledStarsItem> BOTTLED_STARS = ITEM_REGISTER.registerItem(
            "bottled_stars", BottledStarsItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<RadiancePrismItem> RADIANCE_PRISM = ITEM_REGISTER.registerItem(
            "radiance_prism", RadiancePrismItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<CelestialMantleItem> CELESTIAL_MANTLE = ITEM_REGISTER.registerItem(
            "celestial_mantle", CelestialMantleItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<AstralShellItem> ASTRAL_SHELL = ITEM_REGISTER.registerItem(
            "astral_shell", AstralShellItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<RainySeasonItem> RAINY_SEASON = ITEM_REGISTER.registerItem(
            "rainy_season", RainySeasonItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<NightHunterCrownItem> NIGHT_HUNTER_CROWN = ITEM_REGISTER.registerItem(
            "night_hunter_crown", NightHunterCrownItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<StarlightArrowItem> STARLIGHT_ARROW = ITEM_REGISTER.registerItem(
            "starlight_arrow", StarlightArrowItem::new, new Item.Properties());

    public static final DeferredItem<WhereStarsReturnItem> WHERE_STARS_RETURN = ITEM_REGISTER.registerItem(
            "where_stars_return", WhereStarsReturnItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<StarblessedAnkhItem> STARBLESSED_ANKH = ITEM_REGISTER.registerItem(
            "starblessed_ankh", StarblessedAnkhItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<LibraItem> LIBRA = ITEM_REGISTER.registerItem(
            "libra", LibraItem::new, new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<GuidingStarItem> GUIDING_STAR = ITEM_REGISTER.registerItem(
            "guiding_star", GuidingStarItem::new, new Item.Properties().stacksTo(1).fireResistant());

    private ItemsAA() {}
}
