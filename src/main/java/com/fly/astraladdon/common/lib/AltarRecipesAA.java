package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.resources.ResourceLocation;

public final class AltarRecipesAA {

    public static final ResourceLocation ASTRAL_BLADE = AstralAddon.key("altar/astral_blade");
    public static final ResourceLocation REFORGE = AstralAddon.key("altar/astral_blade_reforge");
    public static final ResourceLocation RECALL = AstralAddon.key("altar/astral_blade_recall");
    public static final ResourceLocation BOTTLED_STARS = AstralAddon.key("altar/bottled_stars");

    public static final ResourceLocation CELESTIAL_MANTLE = AstralAddon.key("altar/celestial_mantle");
    public static final ResourceLocation RADIANCE_PRISM = AstralAddon.key("altar/radiance_prism");
    public static final ResourceLocation ASTRAL_SHELL = AstralAddon.key("altar/astral_shell");
    public static final ResourceLocation RAINY_SEASON = AstralAddon.key("altar/rainy_season");
    public static final ResourceLocation NIGHT_HUNTER_CROWN = AstralAddon.key("altar/night_hunter_crown");
    public static final ResourceLocation WHERE_STARS_RETURN = AstralAddon.key("altar/where_stars_return");
    public static final ResourceLocation STARBLESSED_ANKH = AstralAddon.key("altar/starblessed_ankh");

    public static ResourceLocation focus(BladeAttunement star) {
        return AstralAddon.key("altar/astral_blade_focus/" + star.id().getPath());
    }

    public static boolean isFocus(ResourceLocation id) {
        return id.getNamespace().equals(AstralAddon.MODID) && id.getPath().startsWith("altar/astral_blade_focus/");
    }

    private AltarRecipesAA() {}
}
