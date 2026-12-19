package com.fly.astraladdon.mixin;

import com.fly.astraladdon.AstralAddon;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.research.ResearchNode;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = ResearchNode.class, remap = false)
abstract class ResearchNodeMixin {
    @Unique private static final ResourceLocation ASTRALADDON$ATTUNEMENT_ALTAR = AstralSorcery.key("attunement_altar");
    @Unique private static final ResourceLocation ASTRALADDON$STELLAR_MANA = AstralAddon.key("stellar_mana");
    @Unique private static final ResourceLocation ASTRALADDON$RESPLENDENT_PRISM = AstralSorcery.key("resplendent_prism");
    @Unique private static final ResourceLocation ASTRALADDON$ASTRAL_SHELL = AstralAddon.key("astral_shell");

    @Shadow @Final private ResourceLocation key;
    @Shadow @Final private List<ResourceLocation> connections;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void astraladdon$linkAddonNodes(CallbackInfo callback) {
        if (key.equals(ASTRALADDON$ATTUNEMENT_ALTAR) && !connections.contains(ASTRALADDON$STELLAR_MANA)) {
            connections.add(ASTRALADDON$STELLAR_MANA);
        } else if (key.equals(ASTRALADDON$RESPLENDENT_PRISM) && !connections.contains(ASTRALADDON$ASTRAL_SHELL)) {
            connections.add(ASTRALADDON$ASTRAL_SHELL);
        }
    }
}
