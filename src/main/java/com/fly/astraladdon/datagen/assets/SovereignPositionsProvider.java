package com.fly.astraladdon.datagen.assets;

import com.fly.astraladdon.AstralAddon;
import hellfirepvp.astralsorcery.client.datagen.ConstellationPositionProvider;
import net.minecraft.data.PackOutput;

public final class SovereignPositionsProvider extends ConstellationPositionProvider {
    public SovereignPositionsProvider(PackOutput output) {
        super(output, AstralAddon.MODID);
    }

    @Override public void registerPositions() {
        // AS 2.0.3 supplies ten positions sorted by pitch. Append two beyond its highest pitch.
        add(167F, 60F);
        add(350F, 62F);
    }
}
