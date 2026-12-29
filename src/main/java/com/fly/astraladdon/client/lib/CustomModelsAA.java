package com.fly.astraladdon.client.lib;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;

public final class CustomModelsAA {

    public static final ModelResourceLocation ASTRAL_BLADE =
            ModelResourceLocation.standalone(AstralAddon.key("item/astral_blade"));
    public static final ModelResourceLocation ASTRAL_BLADE_WHITE =
            ModelResourceLocation.standalone(AstralAddon.key("item/astral_blade_white"));
    public static final ModelResourceLocation ASTRAL_BLADE_DARK =
            ModelResourceLocation.standalone(AstralAddon.key("item/astral_blade_dark"));
    public static final ModelResourceLocation ASTRAL_BLADE_GLOW =
            ModelResourceLocation.standalone(AstralAddon.key("item/astral_blade_glow"));
    public static final ModelResourceLocation ASTRAL_BLADE_EDGE =
            ModelResourceLocation.standalone(AstralAddon.key("item/astral_blade_edge"));

    private CustomModelsAA() {}

    public static void registerCustomModels(ModelEvent.RegisterAdditional event) {
        event.register(ASTRAL_BLADE);
        event.register(ASTRAL_BLADE_WHITE);
        event.register(ASTRAL_BLADE_DARK);
        event.register(ASTRAL_BLADE_GLOW);
        event.register(ASTRAL_BLADE_EDGE);
    }
}
