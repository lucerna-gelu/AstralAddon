package com.fly.astraladdon;

import com.fly.astraladdon.common.CommonProxy;
import com.fly.astraladdon.common.config.ModConfigAA;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(AstralAddon.MODID)
public final class AstralAddon {

    public static final String MODID = "astraladdon";

    public AstralAddon(IEventBus modBus, ModContainer container) {
        ModConfigAA.register(container);
        CommonProxy.initialize(modBus);
    }

    public static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
