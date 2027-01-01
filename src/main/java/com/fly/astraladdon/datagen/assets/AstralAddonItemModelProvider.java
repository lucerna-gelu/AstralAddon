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

public class AstralAddonItemModelProvider extends ItemModelProvider {

    public AstralAddonItemModelProvider(PackOutput output, ExistingFileHelper fileHelper) {
        super(output, AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void registerModels() {
        ItemModelBuilder bottle = this.singleTexture(
                "bottled_stars", this.mcLoc("item/generated"), "layer0", this.modLoc("item/bottled_stars"));
        for (int count = 1; count <= BottledStarsItem.MAX_VISIBLE_STARS; count++) {
            String name = "bottled_stars_" + count;
            ItemModelBuilder filled = this.singleTexture(
                    name, this.mcLoc("item/generated"), "layer0", this.modLoc("item/bottled_stars"))
                    .texture("layer1", this.modLoc("item/bottled_stars/" + count));
            bottle.override()
                    .predicate(BottledStarsItem.STARS_PROPERTY, count / (float) BottledStarsItem.MAX_VISIBLE_STARS)
                    .model(filled)
                    .end();
        }
        this.singleTexture("celestial_mantle", this.mcLoc("item/generated"), "layer0", this.modLoc("item/celestial_mantle"));
        this.singleTexture("astral_shell", this.mcLoc("item/generated"), "layer0", this.modLoc("item/astral_shell"));
        this.singleTexture("night_hunter_crown", this.mcLoc("item/generated"), "layer0", this.modLoc("item/night_hunter_crown"));
        this.singleTexture("starlight_arrow", this.mcLoc("item/generated"), "layer0", this.modLoc("item/starlight_arrow"));
        this.singleTexture("where_stars_return", this.mcLoc("item/generated"), "layer0", this.modLoc("item/where_stars_return"));
        this.singleTexture("starblessed_ankh", this.mcLoc("item/generated"), "layer0", this.modLoc("item/starblessed_ankh"));

        ItemModelBuilder guidingStar = this.singleTexture(
                "guiding_star", this.mcLoc("item/generated"), "layer0", this.modLoc("item/dimmed_star"));
        String[] starStageTextures = {"item/dimmed_star_1", "item/dimmed_star_2", "item/guiding_star"};
        for (int stage = 1; stage <= GuidingStarItem.STAGE_RADIANT; stage++) {
            ItemModelBuilder stageModel = this.singleTexture(
                    "guiding_star_" + stage, this.mcLoc("item/generated"),
                    "layer0", this.modLoc(starStageTextures[stage - 1]));
            guidingStar.override()
                    .predicate(GuidingStarItem.STAGE_PROPERTY, (float) stage)
                    .model(stageModel)
                    .end();
        }

        // Composite mirror model: opaque extruded frame + single-slab translucent lens
        // so the lens avoids internal pixel-extrusion seams and front/back parallax ghosting.
        ItemModelBuilder prismFrame = this.nested()
                .parent(this.getExistingFile(this.mcLoc("item/generated")))
                .texture("layer0", this.modLoc("item/radiance_prism_frame"))
                .renderType("minecraft:cutout");
        ItemModelBuilder prismLens = this.nested()
                .texture("lens", this.modLoc("item/radiance_prism_lens"))
                .renderType("minecraft:translucent")
                .element()
                .from(0F, 0F, 7.95F)
                .to(16F, 16F, 8.05F)
                .shade(false)
                .face(Direction.SOUTH).uvs(0F, 0F, 16F, 16F).texture("#lens").end()
                .face(Direction.NORTH).uvs(16F, 0F, 0F, 16F).texture("#lens").end()
                .end();
        this.withExistingParent("radiance_prism", this.mcLoc("item/generated"))
                .texture("particle", this.modLoc("item/radiance_prism_frame"))
                .customLoader(CompositeModelBuilder::begin)
                .child("frame", prismFrame)
                .child("lens", prismLens)
                .itemRenderOrder("frame", "lens")
                .end();

        ItemModelBuilder cache = this.withExistingParent("starlight_cache", this.mcLoc("block/block"))
                .texture("particle", this.mcLoc("block/crying_obsidian"))
                .texture("sky", this.mcLoc("block/crying_obsidian"))
                .texture("rim", this.mcLoc("block/gold_block"))
                .texture("star", this.mcLoc("block/sea_lantern"));
        box(cache, 2F, 2F, 3F, 14F, 8F, 13F, "#sky");
        box(cache, 2F, 9F, 3F, 14F, 13F, 13F, "#sky");
        box(cache, 2F, 8F, 3F, 14F, 9F, 13F, "#rim");
        for (int strapX : new int[]{3, 12}) {
            box(cache, strapX, 1.9F, 2.9F, strapX + 1, 13.1F, 13.1F, "#rim");
        }
        box(cache, 7.5F, 5F, 2F, 8.5F, 12F, 3F, "#star");
        box(cache, 5.5F, 8F, 2.1F, 10.5F, 9F, 3F, "#star");
        box(cache, 7F, 7.5F, 1.9F, 9F, 9.5F, 3F, "#rim");

        this.withExistingParent("astral_blade", this.mcLoc("item/handheld"))
                .texture("layer0", this.modLoc("item/astral_blade"));
        this.withExistingParent("astral_blade_white", this.mcLoc("item/handheld"))
                .texture("layer0", this.modLoc("item/astral_blade_white"));
        this.withExistingParent("astral_blade_dark", this.mcLoc("item/handheld"))
                .texture("layer0", this.modLoc("item/astral_blade_dark"));
        this.withExistingParent("astral_blade_glow", this.mcLoc("item/handheld"))
                .texture("layer0", this.modLoc("item/astral_blade_glow"));
        this.withExistingParent("astral_blade_edge", this.mcLoc("item/handheld"))
                .texture("layer0", this.modLoc("item/astral_blade_edge"));

        ItemModelBuilder umbrella2d = this.nested()
                .parent(this.getExistingFile(this.mcLoc("item/generated")))
                .texture("layer0", this.modLoc("item/rainy_season"));
        ItemModelBuilder umbrella3d = this.nested()
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", this.modLoc("item/rainy_season"))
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
        this.getBuilder("rainy_season")
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", this.modLoc("item/rainy_season"))
                .customLoader(SeparateTransformsModelBuilder::begin)
                .base(umbrella3d)
                .perspective(ItemDisplayContext.GUI, umbrella2d)
                .perspective(ItemDisplayContext.FIXED, umbrella2d)
                .end();

        ItemModelBuilder libraIcon = this.nested()
                .parent(this.getExistingFile(this.mcLoc("item/generated")))
                .texture("layer0", this.modLoc("item/libra"));
        ItemModelBuilder libra3d = this.nested()
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", this.modLoc("item/libra"))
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
        this.getBuilder("libra")
                .guiLight(BlockModel.GuiLight.FRONT)
                .texture("particle", this.modLoc("item/libra"))
                .customLoader(SeparateTransformsModelBuilder::begin)
                .base(libra3d)
                .perspective(ItemDisplayContext.GUI, libraIcon)
                .perspective(ItemDisplayContext.FIXED, libraIcon)
                .end();
    }

    private static void box(ItemModelBuilder model, float minX, float minY, float minZ,
                            float maxX, float maxY, float maxZ, String texture) {
        model.element().from(minX, minY, minZ).to(maxX, maxY, maxZ)
                .allFaces((direction, face) -> face.texture(texture))
                .end();
    }
}
