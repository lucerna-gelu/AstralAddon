package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class AstralWishRegistry {

    private static final Map<ResourceLocation, WishOffering> OFFERINGS = new ConcurrentHashMap<>();

    static {
        register(
                ArtifactTypesAS.AXIOMATIC.getId(),
                "guiding_star.astraladdon.wish.axiomatic",
                WishEffectPalette.of(ConstellationsAA.LIBRA_THEME_COLOR, WishEffectPalette.WhisperMotif.EQUINOX_SCALES),
                WishOutcome.item(ItemsAA.LIBRA::toStack)
        );
        register(
                ArtifactTypesAS.ASTRIFORM.getId(),
                Coronation.WISH,
                WishEffectPalette.of(0x3989ED, 0x80DAFF, 0xF5FCFF, WishEffectPalette.WhisperMotif.SOVEREIGN),
                new WishOutcome() {
                    @Override
                    @Nullable
                    public Component rejectionMessage(ServerLevel level, ServerPlayer player) {
                        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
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
                    public ResourceLocation ceremonyId() {
                        return Coronation.CEREMONY_ID;
                    }
                }
        );
        register(
                ArtifactTypesAS.SPECTRAL.getId(),
                SpectralAuthority.WISH,
                WishEffectPalette.of(0x58A6FF, 0x8C5BFF, 0xE8F7FF, WishEffectPalette.WhisperMotif.SPECTRAL),
                new WishOutcome() {
                    @Override
                    @Nullable
                    public Component rejectionMessage(ServerLevel level, ServerPlayer player) {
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

    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, WishOutcome outcome) {
        register(artifactTypeId, wishMessageKey, effectPalette, outcome,
                SoundsAA.GUIDING_STAR_WISH, SoundsAA.GUIDING_STAR_GRANT);
    }

    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, WishOutcome outcome,
                                DeferredHolder<SoundEvent, SoundEvent> wishSound,
                                DeferredHolder<SoundEvent, SoundEvent> grantSound) {
        OFFERINGS.put(artifactTypeId, new WishOffering(
                artifactTypeId,
                wishMessageKey,
                effectPalette != null ? effectPalette : WishEffectPalette.DEFAULT,
                outcome,
                wishSound != null ? wishSound : SoundsAA.GUIDING_STAR_WISH,
                grantSound != null ? grantSound : SoundsAA.GUIDING_STAR_GRANT));
    }

    public static void register(ResourceLocation artifactTypeId, String wishMessageKey,
                                WishEffectPalette effectPalette, Supplier<ItemStack> rewardFactory) {
        register(artifactTypeId, wishMessageKey, effectPalette, WishOutcome.item(rewardFactory));
    }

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

    @FunctionalInterface
    public interface WishOutcome {

        /**
         * Grants the wish reward. Return a non-empty {@link ItemStack} to spawn a descending reward item
         * above the pool, or {@link ItemStack#EMPTY} when granted directly to the player.
         */
        ItemStack grant(ServerLevel level, ServerPlayer player);

        @Nullable
        default Component rejectionMessage(ServerLevel level, ServerPlayer player) {
            return null;
        }

        @Nullable
        default ResourceLocation ceremonyId() {
            return null;
        }

        static WishOutcome item(Supplier<ItemStack> rewardFactory) {
            return (level, player) -> rewardFactory.get();
        }
    }

    public record WishOffering(
            ResourceLocation artifactTypeId,
            String wishMessageKey,
            WishEffectPalette effectPalette,
            WishOutcome outcome,
            DeferredHolder<SoundEvent, SoundEvent> wishSound,
            DeferredHolder<SoundEvent, SoundEvent> grantSound) {

        public ItemStack grant(ServerLevel level, ServerPlayer player) {
            return this.outcome.grant(level, player);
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
}
