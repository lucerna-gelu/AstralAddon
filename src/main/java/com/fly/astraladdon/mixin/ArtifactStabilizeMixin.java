package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.GuidingStarItem;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityArtifact;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks Astral Sorcery's Artifact stabilization moment so a Stage-0 Dimmed Star carried in
 * the player's inventory awakens to Stage-1 (微光) when any Artifact becomes STABLE.
 */
@Mixin(value = ItemEntityArtifact.class, remap = false)
abstract class ArtifactStabilizeMixin {
    @Inject(method = "finishTriggerSuccess", at = @At("TAIL"))
    private void astraladdon$onArtifactStabilized(ServerLevel sLevel, CallbackInfo ci) {
        ItemEntityArtifact self = (ItemEntityArtifact) (Object) this;
        self.getArtifactComponent().ifPresent(cmp -> {
            if (cmp.stability() == ArtifactStability.STABLE) {
                GuidingStarItem.onArtifactStabilized(sLevel, self);
            }
        });
    }
}
