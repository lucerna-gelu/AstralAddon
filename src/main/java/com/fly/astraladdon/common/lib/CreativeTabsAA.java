package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.item.GuidingStarItem;
import hellfirepvp.astralsorcery.common.lib.CreativeTabsAS;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class CreativeTabsAA {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TAB_REGISTER =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AstralAddon.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> COMMON =
            CREATIVE_TAB_REGISTER.register("common", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.astraladdon"))
                    .icon(ItemsAA.ASTRAL_BLADE::toStack)
                    .withTabsBefore(CreativeTabsAS.CREATIVE_TAB_AS.getId())
                    .displayItems((parameters, output) -> {
                        output.accept(ItemsAA.ASTRAL_BLADE.toStack());
                        output.accept(ItemsAA.STARLIGHT_CACHE.toStack());
                        output.accept(ItemsAA.BOTTLED_STARS.toStack());
                        output.accept(ItemsAA.CELESTIAL_MANTLE.toStack());
                        output.accept(ItemsAA.ASTRAL_SHELL.toStack());
                        output.accept(ItemsAA.RADIANCE_PRISM.toStack());
                        output.accept(ItemsAA.RAINY_SEASON.toStack());
                        output.accept(ItemsAA.LIBRA.toStack());
                        output.accept(GuidingStarItem.createStageStack(GuidingStarItem.STAGE_DIM));
                        output.accept(GuidingStarItem.createStageStack(GuidingStarItem.STAGE_GLIMMER));
                        output.accept(GuidingStarItem.createStageStack(GuidingStarItem.STAGE_LUSTRE));
                        output.accept(ItemsAA.GUIDING_STAR.toStack());
                        output.accept(ItemsAA.NIGHT_HUNTER_CROWN.toStack());
                        output.accept(ItemsAA.WHERE_STARS_RETURN.toStack());
                        output.accept(ItemsAA.STARBLESSED_ANKH.toStack());
                    })
                    .build());
}
