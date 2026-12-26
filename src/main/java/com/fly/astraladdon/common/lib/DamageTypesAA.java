package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class DamageTypesAA {
    public static final ResourceKey<DamageType> BLADE =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("blade"));
    public static final ResourceKey<DamageType> BLADE_ECHO =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("blade_echo"));
    public static final ResourceKey<DamageType> STARFIRE =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("starfire"));
    public static final ResourceKey<DamageType> BOTTLED_STAR =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("bottled_star"));
    public static final ResourceKey<DamageType> PRISM_BOLT =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("prism_bolt"));
    public static final ResourceKey<DamageType> PRISM_BEAM =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("prism_beam"));
    public static final ResourceKey<DamageType> STAR_RAIN =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("star_rain"));
    public static final ResourceKey<DamageType> VOLLEY_ARROW =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("volley_arrow"));
    public static final ResourceKey<DamageType> LIBRA_FATE =
            ResourceKey.create(Registries.DAMAGE_TYPE, AstralAddon.key("libra_fate"));

    private DamageTypesAA() {}

    public static Holder<DamageType> holder(Level level, ResourceKey<DamageType> key) {
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key);
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> key, @Nullable Entity attacker) {
        return new DamageSource(holder(level, key), attacker);
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> key,
                                      @Nullable Entity direct, @Nullable Entity attacker) {
        return new DamageSource(holder(level, key), direct, attacker);
    }
}
