package com.fly.astraladdon.datagen.assets;

import com.fly.astraladdon.AstralAddon;
import hellfirepvp.astralsorcery.client.datagen.ConstellationPositionProvider;
import net.minecraft.data.PackOutput;

public class SovereignPositionsProvider extends ConstellationPositionProvider {

    public SovereignPositionsProvider(PackOutput output) {
        super(output, AstralAddon.MODID);
    }

    @Override
    public void registerPositions() {
        // Append two sky positions beyond the ten default pitches.
        this.add(167F, 60F);
        this.add(350F, 62F);
    }
}
