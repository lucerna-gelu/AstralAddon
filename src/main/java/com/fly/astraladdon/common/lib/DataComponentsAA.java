package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.component.BladeSlotsComponent;
import com.fly.astraladdon.common.component.PrismStarsComponent;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

public final class DataComponentsAA {
    public static final DeferredRegister<DataComponentType<?>> COMPONENT_TYPE_REGISTER =
            DeferredRegister.create(BuiltInRegistries.DATA_COMPONENT_TYPE, AstralAddon.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BladeSlotsComponent>> BLADE_SLOTS =
            COMPONENT_TYPE_REGISTER.register("blade_slots", () -> DataComponentType.<BladeSlotsComponent>builder()
                    .persistent(BladeSlotsComponent.CODEC)
                    .networkSynchronized(BladeSlotsComponent.STREAM_CODEC)
                    .build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PrismStarsComponent>> PRISM_STARS =
            COMPONENT_TYPE_REGISTER.register("prism_stars", () -> DataComponentType.<PrismStarsComponent>builder()
                    .persistent(PrismStarsComponent.CODEC)
                    .networkSynchronized(PrismStarsComponent.STREAM_CODEC)
                    .build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> NIGHT_HUNTER_VOLLEY =
            COMPONENT_TYPE_REGISTER.register("night_hunter_volley", () -> DataComponentType.<Boolean>builder()
                    .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GUIDING_STAR_STAGE =
            COMPONENT_TYPE_REGISTER.register("guiding_star_stage", () -> DataComponentType.<Integer>builder()
                    .persistent(Codec.intRange(0, 3)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Map<ResourceLocation, Integer>>> GUIDING_STAR_LUMENS =
            COMPONENT_TYPE_REGISTER.register("guiding_star_lumens", () -> DataComponentType.<Map<ResourceLocation, Integer>>builder()
                    .persistent(Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT))
                    .networkSynchronized(ByteBufCodecs.map(LinkedHashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT))
                    .build());

    private DataComponentsAA() {}
}
