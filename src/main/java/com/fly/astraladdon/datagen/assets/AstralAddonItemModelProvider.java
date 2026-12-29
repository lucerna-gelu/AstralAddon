package com.fly.astraladdon.datagen.assets;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.item.BottledStarsItem;
import com.fly.astraladdon.common.item.GuidingStarItem;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.core.Direction;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.loaders.CompositeModelBuilder;
import net.neoforged.neoforge.client.model.generators.loaders.SeparateTransformsModelBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public final class AstralAddonItemModelProvider extends ItemModelProvider {

    public AstralAddonItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, AstralAddon.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        var bottle = singleTexture("bottled_stars", mcLoc("item/generated"), "layer0", modLoc("item/bottled_stars"));
        for (int count = 1; count <= BottledStarsItem.MAX_VISIBLE_STARS; count++) {
            String name = "bottled_stars_" + count;
            var filled = singleTexture(name, mcLoc("item/generated"), "layer0", modLoc("item/bottled_stars"))
                    .texture("layer1", modLoc("item/bottled_stars/" + count));
            bottle.override().predicate(BottledStarsItem.STARS_PROPERTY, count / (float) BottledStarsItem.MAX_VISIBLE_STARS)
                    .model(filled).end();
        }
        singleTexture("celestial_mantle", mcLoc("item/generated"), "layer0", modLoc("item/celestial_mantle"));
        singleTexture("astral_shell", mcLoc("item/generated"), "layer0", modLoc("item/astral_shell"));
        singleTexture("night_hunter_crown", mcLoc("item/generated"), "layer0", modLoc("item/night_hunter_crown"));
        singleTexture("starlight_arrow", mcLoc("item/generated"), "layer0", modLoc("item/starlight_arrow"));
        singleTexture("where_stars_return", mcLoc("item/generated"), "layer0", modLoc("item/where_stars_return"));
        singleTexture("starblessed_ankh", mcLoc("item/generated"), "layer0", modLoc("item/starblessed_ankh"));
        var guidingStar = singleTexture("guiding_star", mcLoc("item/generated"), "layer0", modLoc("item/dimmed_star"));
        String[] starStageTextures = {"item/dimmed_star_1", "item/dimmed_star_2", "item/guiding_star"};
        for (int stage = 1; stage <= GuidingStarItem.STAGE_RADIANT; stage++) {
            var stageModel = singleTexture("guiding_star_" + stage, mcLoc("item/generated"),
                    "layer0", modLoc(starStageTextures[stage - 1]));
            guidingStar.override().predicate(GuidingStarItem.STAGE_PROPERTY, (float) stage)
                    .model(stageModel).end();
        }

        // Composite mirror model: 100% opaque extruded white-gold frame + single-slab translucent milky lens
        // so the lens never gets pixel-extruded internal cuboid seams or front/back parallax ghosting.
        var prismFrame = nested()
                .parent(getExistingFile(mcLoc("item/generated")))
                .texture("layer0", modLoc("item/radiance_prism_frame"))
                .renderType("minecraft:cutout");
        var prismLens = nested()
                .texture("lens", modLoc("item/radiance_prism_lens"))
                .renderType("minecraft:translucent")
                .element()
                .from(0F, 0F, 7.95F)
                .to(16F, 16F, 8.05F)
                .shade(false)
                .face(Direction.SOUTH).uvs(0F, 0F, 16F, 16F).texture("#lens").end()
                .face(Direction.NORTH).uvs(16F, 0F, 0F, 16F).texture("#lens").end()
                .end();
        withExistingParent("radiance_prism", mcLoc("item/generated"))
                .texture("particle", modLoc("item/radiance_prism_frame"))
                .customLoader(CompositeModelBuilder::begin)
                .child("frame", prismFrame)
                .child("lens", prismLens)
                .itemRenderOrder("frame", "lens")
                .end();

        var cache = withExistingParent("starlight_cache", mcLoc("block/block"))
                .texture("particle", mcLoc("block/crying_obsidian"))
                .texture("sky", mcLoc("block/crying_obsidian"))
                .texture("rim", mcLoc("block/gold_block"))
                .texture("star", mcLoc("block/sea_lantern"));
        box(cache, 2, 2, 3, 14, 8, 13, "#sky");
        box(cache, 2, 9, 3, 14, 13, 13, "#sky");
        box(cache, 2, 8, 3, 14, 9, 13, "#rim");
        for (int x : new int[]{3, 12}) box(cache, x, 1.9F, 2.9F, x + 1, 13.1F, 13.1F, "#rim");
        box(cache, 7.5F, 5, 2, 8.5F, 12, 3, "#star");
        box(cache, 5.5F, 8, 2.1F, 10.5F, 9, 3, "#star");
        box(cache, 7, 7.5F, 1.9F, 9, 9.5F, 3, "#rim");

        withExistingParent("astral_blade", mcLoc("item/handheld"))
                .texture("layer0", modLoc("item/astral_blade"));
        withExistingParent("astral_blade_white", mcLoc("item/handheld"))
                .texture("layer0", modLoc("item/astral_blade_white"));
        withExistingParent("astral_blade_dark", mcLoc("item/handheld"))
                .texture("layer0", modLoc("item/astral_blade_dark"));
        withExistingParent("astral_blade_glow", mcLoc("item/handheld"))
                .texture("layer0", modLoc("item/astral_blade_glow"));
        withExistingParent("astral_blade_edge", mcLoc("item/handheld"))
                .texture("layer0", modLoc("item/astral_blade_edge"));

        var umbrella2d = nested()
                .parent(getExistingFile(mcLoc("item/generated")))
                .texture("layer0", modLoc("item/rainy_season"));
        var umbrella3d = nested()
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", modLoc("item/rainy_season"))
                .transforms()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 2.5F, 1.0F).scale(0.85F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 2.5F, 1.0F).scale(0.85F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                .rotation(8F, 0F, -6F).translation(1.5F, -2.2F, -1.5F).scale(0.75F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                .rotation(8F, 0F, -6F).translation(1.5F, -2.2F, -1.5F).scale(0.75F).end()
                .transform(ItemDisplayContext.HEAD)
                .translation(0F, 11F, 0F).scale(1.0F).end()
                .transform(ItemDisplayContext.GROUND)
                .rotation(0F, 0F, 0F).translation(0F, 4.2F, 0F).scale(0.62F).end()
                .end();
        getBuilder("rainy_season")
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", modLoc("item/rainy_season"))
                .customLoader(SeparateTransformsModelBuilder::begin)
                .base(umbrella3d)
                .perspective(ItemDisplayContext.GUI, umbrella2d)
                .perspective(ItemDisplayContext.FIXED, umbrella2d)
                .end();

        var libraIcon = nested()
                .parent(getExistingFile(mcLoc("item/generated")))
                .texture("layer0", modLoc("item/libra"));
        var libra3d = nested()
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", modLoc("item/libra"))
                .transforms()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 3.0F, 1.0F).scale(0.85F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 3.0F, 1.0F).scale(0.85F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 0F, 0F).scale(1.0F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                .rotation(0F, 0F, 0F).translation(0F, 0F, 0F).scale(1.0F).end()
                .transform(ItemDisplayContext.HEAD)
                .translation(0F, 11F, 0F).scale(1.0F).end()
                .transform(ItemDisplayContext.GROUND)
                .rotation(0F, 0F, 0F).translation(0F, 2.2F, 0F).scale(0.88F).end()
                .end();
        getBuilder("libra")
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", modLoc("item/libra"))
                .customLoader(SeparateTransformsModelBuilder::begin)
                .base(libra3d)
                .perspective(ItemDisplayContext.GUI, libraIcon)
                .perspective(ItemDisplayContext.FIXED, libraIcon)
                .end();
    }

    private static void box(ItemModelBuilder model, float x, float y, float z, float x2, float y2, float z2, String texture) {
        model.element().from(x, y, z).to(x2, y2, z2).allFaces((direction, face) -> face.texture(texture)).end();
    }
}
