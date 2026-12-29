package com.fly.astraladdon.datagen;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.datagen.assets.AstralAddonBlockStateProvider;
import com.fly.astraladdon.datagen.assets.AstralAddonItemModelProvider;
import com.fly.astraladdon.datagen.data.block.AstralAddonBlockTagsProvider;
import com.fly.astraladdon.datagen.data.damage.AstralAddonDamageTypeTagsProvider;
import com.fly.astraladdon.datagen.data.entity.AstralAddonEntityTagsProvider;
import com.fly.astraladdon.datagen.data.item.AstralAddonItemTagsProvider;
import com.fly.astraladdon.datagen.data.loot.BladeTreasureLootProvider;
import com.fly.astraladdon.datagen.data.perks.BladeAttunementPerkProvider;
import com.fly.astraladdon.datagen.data.perks.StellarManaPerkProvider;
import com.fly.astraladdon.datagen.data.recipes.AstralAddonRecipeProvider;
import com.fly.astraladdon.datagen.data.research.BladeResearchNodeProvider;
import com.fly.astraladdon.datagen.assets.SovereignPositionsProvider;
import com.fly.astraladdon.datagen.data.research.StellarResearchNodeProvider;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.data.event.GatherDataEvent;

@EventBusSubscriber(modid = AstralAddon.MODID)
public final class AstralAddonDataGenerator {

    private AstralAddonDataGenerator() {}

    @SubscribeEvent
    public static void gather(GatherDataEvent event) {
        if (event.includeServer()) {
            event.createDatapackRegistryObjects(new RegistrySetBuilder().add(Registries.DAMAGE_TYPE, damage -> {
                damage.register(DamageTypesAA.BLADE, new DamageType("astraladdon.blade", 0.1F));
                damage.register(DamageTypesAA.BLADE_ECHO, new DamageType("astraladdon.blade_echo", 0.1F));
                damage.register(DamageTypesAA.STARFIRE, new DamageType("astraladdon.starfire", 0.1F));
                damage.register(DamageTypesAA.BOTTLED_STAR, new DamageType("astraladdon.bottled_star", 0.1F));
                damage.register(DamageTypesAA.PRISM_BOLT, new DamageType("astraladdon.prism_bolt", 0.1F));
                damage.register(DamageTypesAA.PRISM_BEAM, new DamageType("astraladdon.prism_beam", 0.1F));
                damage.register(DamageTypesAA.STAR_RAIN, new DamageType("astraladdon.star_rain", 0.1F));
                damage.register(DamageTypesAA.VOLLEY_ARROW, new DamageType("astraladdon.volley_arrow", 0.1F));
                damage.register(DamageTypesAA.LIBRA_FATE, new DamageType("astraladdon.libra_fate", 0.0F));
            }));
        }
        event.getGenerator().addProvider(event.includeClient(), new SovereignPositionsProvider(
                event.getGenerator().getPackOutput()));
        event.getGenerator().addProvider(event.includeClient(), new AstralAddonItemModelProvider(
                event.getGenerator().getPackOutput(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeClient(), new AstralAddonBlockStateProvider(
                event.getGenerator().getPackOutput(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeServer(), new AstralAddonRecipeProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.getGenerator().addProvider(event.includeServer(), new BladeResearchNodeProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.getGenerator().addProvider(event.includeServer(), new StellarResearchNodeProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.getGenerator().addProvider(event.includeServer(), new BladeAttunementPerkProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.getGenerator().addProvider(event.includeServer(), new StellarManaPerkProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.getGenerator().addProvider(event.includeServer(), new AstralAddonDamageTypeTagsProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeServer(), new AstralAddonItemTagsProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeServer(), new AstralAddonBlockTagsProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeServer(), new AstralAddonEntityTagsProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider(), event.getExistingFileHelper()));
        event.getGenerator().addProvider(event.includeServer(), new BladeTreasureLootProvider(
                event.getGenerator().getPackOutput(), event.getLookupProvider()));
    }
}
