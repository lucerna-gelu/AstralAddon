package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.entity.BottledStarProjectile;
import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.entity.RadianceBoltProjectile;
import com.fly.astraladdon.common.entity.RainySeasonStarProjectile;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EntitiesAA {

    public static final DeferredRegister<EntityType<?>> ENTITY_REGISTER =
            DeferredRegister.create(Registries.ENTITY_TYPE, AstralAddon.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<AstralBladeEntity>> ASTRAL_BLADE =
            ENTITY_REGISTER.register("astral_blade", () -> EntityType.Builder
                    .of(AstralBladeEntity::new, MobCategory.MISC)
                    .sized(0.65F, 0.65F)
                    .fireImmune()
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(AstralAddon.key("astral_blade").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<BottledStarProjectile>> BOTTLED_STAR =
            ENTITY_REGISTER.register("bottled_star", () -> EntityType.Builder
                    .of(BottledStarProjectile::new, MobCategory.MISC)
                    .sized(0.22F, 0.22F).noSave().noSummon()
                    .clientTrackingRange(5).updateInterval(1)
                    .build(AstralAddon.key("bottled_star").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<RadianceBoltProjectile>> RADIANCE_BOLT =
            ENTITY_REGISTER.register("radiance_bolt", () -> EntityType.Builder
                    .of(RadianceBoltProjectile::new, MobCategory.MISC)
                    .sized(0.28F, 0.28F).noSave().noSummon()
                    .clientTrackingRange(6).updateInterval(1)
                    .build(AstralAddon.key("radiance_bolt").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<RainySeasonStarProjectile>> RAINY_SEASON_STAR =
            ENTITY_REGISTER.register("rainy_season_star", () -> EntityType.Builder
                    .of(RainySeasonStarProjectile::new, MobCategory.MISC)
                    .sized(0.32F, 0.32F).noSave().noSummon()
                    .clientTrackingRange(16).updateInterval(1)
                    .build(AstralAddon.key("rainy_season_star").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<StarlightArrowProjectile>> STARLIGHT_ARROW =
            ENTITY_REGISTER.register("starlight_arrow", () -> EntityType.Builder.<StarlightArrowProjectile>of(
                            StarlightArrowProjectile::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F).noSave().noSummon()
                    .clientTrackingRange(12).updateInterval(1)
                    .build(AstralAddon.key("starlight_arrow").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<DimmedStarItemEntity>> DIMMED_STAR =
            ENTITY_REGISTER.register("dimmed_star", () -> EntityType.Builder.<DimmedStarItemEntity>of(
                            DimmedStarItemEntity::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(4)
                    .build(AstralAddon.key("dimmed_star").toString()));

    private EntitiesAA() {}
}
