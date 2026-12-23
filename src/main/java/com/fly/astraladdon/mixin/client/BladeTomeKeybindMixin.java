package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.client.screen.tome.page.RenderPageText;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = RenderPageText.class, remap = false)
abstract class BladeTomeKeybindMixin {
    @Unique private static final String ASTRALADDON$RECALL_PAGE = "tome.research.node.astraladdon.celestial_forging.text.1";
    @Shadow @Final private List<FormattedCharSequence> localizedParagraphs;
    @Unique private String astraladdon$recallLabel;
    @Unique private String astraladdon$useLabel;

    @Invoker("buildLines")
    protected abstract List<FormattedCharSequence> astraladdon$buildLines(String unlocalized);

    @ModifyExpressionValue(method = "buildLines", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/locale/Language;getOrDefault(Ljava/lang/String;)Ljava/lang/String;"))
    private String astraladdon$resolveBladeKeybinds(String text, String unlocalized) {
        if (!ASTRALADDON$RECALL_PAGE.equals(unlocalized)) return text;
        astraladdon$recallLabel = Component.keybind(AstralBladeHandler.RECALL_KEY).getString();
        astraladdon$useLabel = Component.keybind("key.use").getString();
        return text.replace("%1$s", astraladdon$recallLabel).replace("%2$s", astraladdon$useLabel);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void astraladdon$refreshBladeKeybinds(CallbackInfo ci) {
        if (astraladdon$recallLabel == null) return;
        if (!astraladdon$recallLabel.equals(Component.keybind(AstralBladeHandler.RECALL_KEY).getString())
                || !astraladdon$useLabel.equals(Component.keybind("key.use").getString())) {
            var updated = astraladdon$buildLines(ASTRALADDON$RECALL_PAGE);
            localizedParagraphs.clear();
            localizedParagraphs.addAll(updated);
        }
    }
}
