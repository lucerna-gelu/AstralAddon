package com.fly.astraladdon;

import com.fly.astraladdon.common.CommonProxy;
import com.fly.astraladdon.common.config.ModConfigAA;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(AstralAddon.MODID)
public class AstralAddon {

    public static final String MODID = "astraladdon";
    public static final Logger LOG = LoggerFactory.getLogger("Astral Addon");

    public AstralAddon(IEventBus modBus, ModContainer container) {
        ModConfigAA.register(container);
        CommonProxy.initialize(modBus);
    }

    public static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
