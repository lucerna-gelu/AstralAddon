package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.GuidingStarItem;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityArtifact;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemEntityArtifact.class, remap = false)
public abstract class MixinItemEntityArtifact {

    @Inject(method = "finishTriggerSuccess", at = @At("TAIL"))
    private void astraladdon$onArtifactStabilized(ServerLevel sLevel, CallbackInfo ci) {
        ItemEntityArtifact self = MiscUtil.cast(this);
        self.getArtifactComponent().ifPresent(cmp -> {
            if (cmp.stability() == ArtifactStability.STABLE) {
                GuidingStarItem.onArtifactStabilized(sLevel, self);
            }
        });
    }
}
