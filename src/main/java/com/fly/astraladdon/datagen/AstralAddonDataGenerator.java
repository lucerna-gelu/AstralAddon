package com.fly.astraladdon.datagen;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import com.fly.astraladdon.datagen.assets.AstralAddonBlockStateProvider;
import com.fly.astraladdon.datagen.assets.AstralAddonItemModelProvider;
import com.fly.astraladdon.datagen.assets.SovereignPositionsProvider;
import com.fly.astraladdon.datagen.data.loot.BladeTreasureLootProvider;
import com.fly.astraladdon.datagen.data.perks.BladeAttunementPerkProvider;
import com.fly.astraladdon.datagen.data.perks.StellarManaPerkProvider;
import com.fly.astraladdon.datagen.data.recipes.AstralAddonRecipeProvider;
import com.fly.astraladdon.datagen.data.research.BladeResearchNodeProvider;
import com.fly.astraladdon.datagen.data.research.StellarResearchNodeProvider;
import com.fly.astraladdon.datagen.data.tags.AstralAddonBlockTagsProvider;
import com.fly.astraladdon.datagen.data.tags.AstralAddonDamageTypeTagsProvider;
import com.fly.astraladdon.datagen.data.tags.AstralAddonEntityTagsProvider;
import com.fly.astraladdon.datagen.data.tags.AstralAddonItemTagsProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import java.util.concurrent.CompletableFuture;

@EventBusSubscriber(modid = AstralAddon.MODID)
public class AstralAddonDataGenerator {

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

        DataGenerator gen = event.getGenerator();
        PackOutput output = gen.getPackOutput();
        ExistingFileHelper fileHelper = event.getExistingFileHelper();
        CompletableFuture<HolderLookup.Provider> lookupProvider = event.getLookupProvider();

        if (event.includeClient()) {
            gen.addProvider(true, new SovereignPositionsProvider(output));
            gen.addProvider(true, new AstralAddonItemModelProvider(output, fileHelper));
            gen.addProvider(true, new AstralAddonBlockStateProvider(output, fileHelper));
        }
        if (event.includeServer()) {
            gen.addProvider(true, new AstralAddonRecipeProvider(output, lookupProvider));
            gen.addProvider(true, new BladeResearchNodeProvider(output, lookupProvider));
            gen.addProvider(true, new StellarResearchNodeProvider(output, lookupProvider));
            gen.addProvider(true, new BladeAttunementPerkProvider(output, lookupProvider));
            gen.addProvider(true, new StellarManaPerkProvider(output, lookupProvider));
            gen.addProvider(true, new AstralAddonDamageTypeTagsProvider(output, lookupProvider, fileHelper));
            gen.addProvider(true, new AstralAddonItemTagsProvider(output, lookupProvider, fileHelper));
            gen.addProvider(true, new AstralAddonBlockTagsProvider(output, lookupProvider, fileHelper));
            gen.addProvider(true, new AstralAddonEntityTagsProvider(output, lookupProvider, fileHelper));
            gen.addProvider(true, new BladeTreasureLootProvider(output, lookupProvider));
        }
    }
}
