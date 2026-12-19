package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.component.BladeSlotsComponent;
import com.fly.astraladdon.common.component.PrismStarsComponent;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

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

    private DataComponentsAA() {}
}
