package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.artifact.ArtifactType;
import hellfirepvp.astralsorcery.common.component.ArtifactComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lib.types.ArtifactTypesAS;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Extensible registry mapping Astral Sorcery stable Artifacts to their Astral Courtyard
 * wish voice line, {@link WishEffectPalette} visual signature, and {@link WishOutcome}.
 */
public final class AstralWishRegistry {
    /**
     * Polymorphic outcome strategy for an Astral Courtyard wish (item grant, authority grant, or custom ceremony).
     */
    @FunctionalInterface
    public interface WishOutcome {
        /**
         * Grants the wish reward. Return a non-empty {@link ItemStack} to spawn a descending reward item
         * above the Wishing Pool, or {@link ItemStack#EMPTY} if the reward was granted directly to the player.
         */
        ItemStack grant(ServerLevel level, ServerPlayer player);

        /**
         * Optional pre-check run before accepting the dropped Artifact.
         * Return {@code null} to accept, or a localized message to reject and nudge the Artifact back.
         */
        @Nullable
        default Component rejectionMessage(ServerLevel level, ServerPlayer player) {
            return null;
        }

        /** Whether this wish triggers the Sovereign coronation sub-ceremony instead of standard transmutation. */
        default boolean startsCoronation() {
            return false;
        }

        static WishOutcome item(Supplier<ItemStack> rewardFactory) {
            return (level, player) -> rewardFactory.get();
        }
    }

    public record WishOffering(
            ResourceLocation artifactTypeId,
            String wishMessageKey,
            WishEffectPalette effectPalette,
            WishOutcome outcome) {

        /** Convenience accessor returning a fresh item reward when applicable. */
        public ItemStack grant(ServerLevel level, ServerPlayer player) {
            return outcome.grant(level, player);
        }
    }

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
        // Axiomatic Artifact -> Libra
        register(
                ArtifactTypesAS.AXIOMATIC.getId(),
                "guiding_star.astraladdon.wish.axiomatic",
                WishEffectPalette.of(ConstellationsAA.LIBRA_THEME_COLOR, WishEffectPalette.WhisperMotif.EQUINOX_SCALES),
                WishOutcome.item(ItemsAA.LIBRA::toStack)
        );
        // Astriform Artifact -> King of Constellations coronation
        register(
                ArtifactTypesAS.ASTRIFORM.getId(),
                Coronation.WISH,
                WishEffectPalette.of(0x3989ED, 0x80DAFF, 0xF5FCFF, WishEffectPalette.WhisperMotif.SOVEREIGN),
                new WishOutcome() {
                    @Override
                    public @Nullable Component rejectionMessage(ServerLevel level, ServerPlayer player) {
                        var bindings = AstralBladeBindings.get(level.getServer());
                        UUID blade = bindings.getBlade(player.getUUID());
                        if (blade == null || bindings.isCrowned(player.getUUID()) || !AstralBladeHandler.canUse(player)) {
                            return Component.translatable("message.astraladdon.crown.requires_blade");
                        }
                        return null;
                    }

                    @Override
                    public ItemStack grant(ServerLevel level, ServerPlayer player) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean startsCoronation() {
                        return true;
                    }
                }
        );
        // Spectral Artifact -> Astral Phantasm (reserved WhisperMotif.SPECTRAL slot for future bespoke animation)
        register(
                ArtifactTypesAS.SPECTRAL.getId(),
                SpectralAuthority.WISH,
                WishEffectPalette.of(0x58A6FF, 0x8C5BFF, 0xE8F7FF, WishEffectPalette.WhisperMotif.SPECTRAL),
                new WishOutcome() {
                    @Override
                    public @Nullable Component rejectionMessage(ServerLevel level, ServerPlayer player) {
                        return SpectralAuthority.has(player)
                                ? Component.translatable("message.astraladdon.spectral.already_granted")
                                : null;
                    }

                    @Override
                    public ItemStack grant(ServerLevel level, ServerPlayer player) {
                        SpectralAuthority.grant(player);
                        return ItemStack.EMPTY;
                    }
                }
        );
    }

    private AstralWishRegistry() {}

    /** Registers a wish offering with a custom {@link WishOutcome} strategy. */
    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, WishOutcome outcome) {
        OFFERINGS.put(artifactTypeId, new WishOffering(
                artifactTypeId,
                wishMessageKey,
                effectPalette != null ? effectPalette : WishEffectPalette.DEFAULT,
                outcome));
    }

    /** Registers an item-granting wish offering with a full {@link WishEffectPalette}. */
    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, Supplier<ItemStack> rewardFactory) {
        register(artifactTypeId, wishMessageKey, effectPalette, WishOutcome.item(rewardFactory));
    }

    /** Convenience overload for single-color item wish themes. */
    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                int primaryRgb, Supplier<ItemStack> rewardFactory) {
        register(artifactTypeId, wishMessageKey, WishEffectPalette.of(primaryRgb), WishOutcome.item(rewardFactory));
    }

    public static Map<ResourceLocation, WishOffering> registeredOfferings() {
        return Collections.unmodifiableMap(OFFERINGS);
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
