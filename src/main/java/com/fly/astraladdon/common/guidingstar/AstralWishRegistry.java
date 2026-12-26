package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.artifact.ArtifactType;
import hellfirepvp.astralsorcery.common.component.ArtifactComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lib.types.ArtifactTypesAS;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Extensible registry mapping Astral Sorcery stable Artifacts (6 official types) to the
 * Astral Realm wish voice line, reusable {@link WishEffectPalette} color theme, and ultimate
 * weapon/curio manifested in response.
 */
public final class AstralWishRegistry {
    public record WishOffering(
            ResourceLocation artifactTypeId,
            String wishMessageKey,
            WishEffectPalette effectPalette,
            Supplier<ItemStack> rewardFactory) {}

    public enum EvaluationKind {
        NOT_ARTIFACT,
        UNSTABLE_ARTIFACT,
        UNMAPPED_STABLE,
        MATCHED
    }

    public record Evaluation(EvaluationKind kind, @Nullable WishOffering offering) {
        public static final Evaluation NOT_ARTIFACT = new Evaluation(EvaluationKind.NOT_ARTIFACT, null);
        public static final Evaluation UNSTABLE_ARTIFACT = new Evaluation(EvaluationKind.UNSTABLE_ARTIFACT, null);
        public static final Evaluation UNMAPPED_STABLE = new Evaluation(EvaluationKind.UNMAPPED_STABLE, null);
    }

    private static final Map<ResourceLocation, WishOffering> OFFERINGS = new LinkedHashMap<>();

    static {
        // Axiomatic Artifact (公理遗物) -> "你渴望公正" -> Libra (天秤座)
        register(
                ArtifactTypesAS.AXIOMATIC.getId(),
                "guiding_star.astraladdon.wish.axiomatic",
                WishEffectPalette.of(ConstellationsAA.LIBRA_THEME_COLOR),
                ItemsAA.LIBRA::toStack
        );
        // Remaining 5 Astral Sorcery Artifact types (sidereal, luminous, chronal, astriform, spectral)
        // can be registered here in one line each by providing their wish key, WishEffectPalette color, and reward.
    }

    private AstralWishRegistry() {}

    /** Registers a wish offering with a full {@link WishEffectPalette} (1-tone, 3-tone, or custom). */
    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, Supplier<ItemStack> rewardFactory) {
        OFFERINGS.put(artifactTypeId, new WishOffering(
                artifactTypeId,
                wishMessageKey,
                effectPalette != null ? effectPalette : WishEffectPalette.DEFAULT,
                rewardFactory));
    }

    /** Convenience overload for single-color wish themes (derives harmonious secondary & core tints automatically). */
    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                int primaryRgb, Supplier<ItemStack> rewardFactory) {
        register(artifactTypeId, wishMessageKey, WishEffectPalette.of(primaryRgb), rewardFactory);
    }

    public static Evaluation evaluate(ItemStack stack) {
        if (stack.isEmpty()) return Evaluation.NOT_ARTIFACT;
        ArtifactComponent cmp = stack.get(DataComponentsAS.ARTIFACT);
        if (cmp == null) return Evaluation.NOT_ARTIFACT;
        if (cmp.stability() != ArtifactStability.STABLE) {
            return Evaluation.UNSTABLE_ARTIFACT;
        }
        ArtifactType type = cmp.artifactType();
        ResourceLocation id = RegistriesAS.REGISTRY_ARTIFACT_TYPES.getKey(type);
        if (id == null) return Evaluation.UNMAPPED_STABLE;
        WishOffering offering = OFFERINGS.get(id);
        return offering != null ? new Evaluation(EvaluationKind.MATCHED, offering) : Evaluation.UNMAPPED_STABLE;
    }
}
