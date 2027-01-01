package com.fly.astraladdon.common.attunement;

import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.crystal.CrystalProperty;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum BladeAttunement {

    DISCIDIA(ConstellationsAS.DISCIDIA),
    VICIO(ConstellationsAS.VICIO),
    EVORSIO(ConstellationsAS.EVORSIO),
    ARMARA(ConstellationsAS.ARMARA),
    AEVITAS(ConstellationsAS.AEVITAS),
    LUCERNA(ConstellationsAS.LUCERNA),
    FORNAX(ConstellationsAS.FORNAX),
    PELOTRIO(ConstellationsAS.PELOTRIO),
    OCTANS(ConstellationsAS.OCTANS),
    HOROLOGIUM(ConstellationsAS.HOROLOGIUM),
    BOOTES(ConstellationsAS.BOOTES),
    MINERALIS(ConstellationsAS.MINERALIS);

    private static final Map<ResourceLocation, BladeAttunement> BY_ID = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(BladeAttunement::id, Function.identity()));

    private final DeferredHolder<BaseConstellation, BaseConstellation> constellation;

    BladeAttunement(DeferredHolder<BaseConstellation, BaseConstellation> constellation) {
        this.constellation = constellation;
    }

    public static List<CrystalProperty> crystalProperties() {
        List<CrystalProperty> properties = new ArrayList<>();
        properties.add(CrystalPropertiesAS.CUT.get());
        properties.add(CrystalPropertiesAS.STARLIGHT_FOCUS.get());
        for (BladeAttunement star : values()) {
            CrystalPropertiesAS.getProperty(star.constellation()).ifPresent(property -> properties.add(property.get()));
        }
        return properties;
    }

    @Nullable
    public static BladeAttunement forConstellation(BaseConstellation constellation) {
        ResourceLocation id = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(constellation);
        return id == null ? null : BY_ID.get(id);
    }

    @Nullable
    public static BladeAttunement fromId(String id) {
        return fromId(ResourceLocation.tryParse(id));
    }

    @Nullable
    public static BladeAttunement fromId(@Nullable ResourceLocation id) {
        return id == null ? null : BY_ID.get(id);
    }

    public ResourceLocation id() {
        return this.constellation.getId();
    }

    public BaseConstellation constellation() {
        return this.constellation.get();
    }

    public Component displayName() {
        return this.constellation().getColoredName();
    }
}
