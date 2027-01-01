package com.fly.astraladdon.common.guidingstar;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WishCeremonyRegistry {

    private static final Map<ResourceLocation, WishCeremony> CEREMONIES = new ConcurrentHashMap<>();

    public static void register(WishCeremony ceremony) {
        CEREMONIES.put(ceremony.getId(), ceremony);
    }

    @Nullable
    public static WishCeremony get(@Nullable ResourceLocation id) {
        return id == null ? null : CEREMONIES.get(id);
    }
}
