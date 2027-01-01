package com.fly.astraladdon.datagen.data.tags;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.DamageTypesAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class AstralAddonDamageTypeTagsProvider extends DamageTypeTagsProvider {

    public AstralAddonDamageTypeTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                             ExistingFileHelper fileHelper) {
        super(output, lookupProvider, AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        this.tag(DamageTypeTags.BYPASSES_COOLDOWN).add(
                DamageTypesAA.BLADE, DamageTypesAA.BLADE_ECHO, DamageTypesAA.STARFIRE,
                DamageTypesAA.BOTTLED_STAR, DamageTypesAA.PRISM_BOLT, DamageTypesAA.PRISM_BEAM,
                DamageTypesAA.STAR_RAIN, DamageTypesAA.VOLLEY_ARROW, DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.BYPASSES_ARMOR).add(DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.BYPASSES_ENCHANTMENTS).add(DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.BYPASSES_EFFECTS).add(DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.BYPASSES_RESISTANCE).add(DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.BYPASSES_SHIELD).add(DamageTypesAA.LIBRA_FATE);
        this.tag(DamageTypeTags.IS_FIRE).add(DamageTypesAA.STARFIRE);
        this.tag(DamageTypeTags.IS_PROJECTILE).add(DamageTypesAA.PRISM_BOLT, DamageTypesAA.VOLLEY_ARROW);
        this.tag(DamageTypeTags.NO_KNOCKBACK).add(
                DamageTypesAA.STARFIRE, DamageTypesAA.PRISM_BEAM, DamageTypesAA.STAR_RAIN,
                DamageTypesAA.VOLLEY_ARROW, DamageTypesAA.LIBRA_FATE);
    }
}
