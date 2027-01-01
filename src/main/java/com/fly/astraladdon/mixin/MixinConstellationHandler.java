package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.level.ConstellationHandler;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = ConstellationHandler.class, remap = false)
public abstract class MixinConstellationHandler implements Sovereign.SkyControl {

    @Unique private int astraladdon$rise;

    @Override
    public void astraladdon$setSky(int rise) {
        this.astraladdon$rise = rise;
    }

    @Inject(method = "getActiveConstellations", at = @At("RETURN"), cancellable = true)
    private void astraladdon$sky(CallbackInfoReturnable<List<BaseConstellation>> cir) {
        if (this.astraladdon$rise == 0) return;
        List<BaseConstellation> list = new ArrayList<>(cir.getReturnValue());
        for (BladeAttunement star : BladeAttunement.values()) {
            int bit = 1 << star.ordinal();
            if ((this.astraladdon$rise & bit) != 0 && !list.contains(star.constellation())) {
                list.add(star.constellation());
            }
        }
        cir.setReturnValue(List.copyOf(list));
    }

    @Inject(method = "getDistributionMultiplier", at = @At("HEAD"), cancellable = true)
    private void astraladdon$distribution(Level level, BaseConstellation cst, CallbackInfoReturnable<Float> cir) {
        if (this.astraladdon$rise == 0) return;
        BladeAttunement star = BladeAttunement.forConstellation(cst);
        if (star == null) return;
        int bit = 1 << star.ordinal();
        if ((this.astraladdon$rise & bit) != 0) {
            cir.setReturnValue(1F);
        }
    }
}
