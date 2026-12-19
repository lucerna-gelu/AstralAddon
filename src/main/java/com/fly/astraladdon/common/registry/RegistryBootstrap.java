package com.fly.astraladdon.common.registry;

import com.fly.astraladdon.common.lib.BlocksAA;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.CreativeTabsAA;
import com.fly.astraladdon.common.lib.DataComponentsAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.recipe.altar.AltarOutputBlade;
import net.neoforged.bus.api.IEventBus;

public final class RegistryBootstrap {

    private RegistryBootstrap() {}

    public static void register(IEventBus modBus) {
        BlocksAA.BLOCKS.register(modBus);
        EntitiesAA.ENTITY_REGISTER.register(modBus);
        ItemsAA.ITEM_REGISTER.register(modBus);
        SoundsAA.SOUND_REGISTER.register(modBus);
        CreativeTabsAA.CREATIVE_TAB_REGISTER.register(modBus);
        DataComponentsAA.COMPONENT_TYPE_REGISTER.register(modBus);
        AttachmentsAA.REGISTER.register(modBus);
        AltarOutputBlade.REGISTER.register(modBus);
        BladeAttunementPerks.register(modBus);
    }
}
