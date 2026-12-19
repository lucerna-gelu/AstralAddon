package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.sound.PlayableSoundInstance;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.common.tile.TileAttunementAltar;
import hellfirepvp.astralsorcery.common.util.ClientObject;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Minimal, uncluttered client visuals for the Fated Star's attunement ritual. */
public final class BladeAttunementEffects {

    private final BaseConstellation constellation;
    private final ClientObject<PlayableSoundInstance> loopSound = new ClientObject<>();

    public BladeAttunementEffects(BaseConstellation constellation) {
        this.constellation = constellation;
    }

    public void play(TileAttunementAltar altar, int tick, Vec3 bladePos) {
        playSounds(altar, tick);

        ColorWrapper tint = constellation.getConstellationColor();
        Vector3 target = new Vector3(bladePos);

        // Sparse constellation trail tracing the orbiting blade's flight path.
        if (tick >= BladeAttunementRecipe.Active.THROW_TICKS && tick <= BladeAttunementRecipe.Active.SETTLE_END && tick % 2 == 0) {
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(target.copy())
                    .setScale(0.11F)
                    .setAlpha(0.55F)
                    .color(FXColorFunction.constant(tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(14);
        }

        // Phase 3a: crisp starlight transfer beams from each constellation relay to the orbiting blade.
        if (tick >= 24 && tick <= 168 && (tick - 24) % 36 == 0) {
            var finder = new TileAttunementAltar.AttunementConstellationFinder(altar.getLevel(), altar.getBlockPos());
            for (BlockPos relay : finder.getConstellationPositions(constellation)) {
                if (!relay.equals(altar.getBlockPos())) {
                    beam(Vector3.atCenter(relay), target.copy(), tint, 0.08, 0.52F, 28);
                }
            }
        }

        // Phase 3b: three escalating sky pillars descending onto the upright blade during the final 3 seconds.
        if (tick == 186 || tick == 206 || tick == 226) {
            double width = switch (tick) {
                case 186 -> 0.26;
                case 206 -> 0.42;
                default -> 0.60;
            };
            beam(target.copy().addY(32), target, tint, width, 0.64F, 28);
        }
    }

    public void stopEffects(TileAttunementAltar altar) {
        loopSound.set(null);
    }

    private void playSounds(TileAttunementAltar altar, int tick) {
        if (tick == 0) {
            PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START)
                    .pos(Vector3.atCenter(altar))
                    .volume(0.65F)
                    .play();
        }
        if (loopSound.isNull()) {
            PlayableSoundInstance sound = PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_LOOP)
                    .pos(Vector3.atCenter(altar))
                    .volume(0.45F)
                    .loop(true)
                    .stopFunction(instance -> !altar.canPlayConstellationEffects(altar.getLevel())
                            || altar.getTileData().getActiveRecipe().isEmpty()
                            || altar.getTileData().getActiveRecipe().get().getRecipe() != BladeAttunementRecipe.INSTANCE)
                    .fadeInTicks(16)
                    .fadeOutTicks(30)
                    .play();
            loopSound.set(sound);
        }
    }

    public static void finish(BlockPos altar, BaseConstellation constellation, RandomSource random) {
        PlayableSoundInstance.of(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH)
                .pos(altar.above()).volume(0.8F).pitch(1.25F).play();
        Vec3 center = Vec3.atBottomCenterOf(altar).add(0, BladeAttunementRecipe.Active.FINISH_HEIGHT, 0);
        ColorWrapper tint = constellation.getConstellationColor();
        for (int i = 0; i < 36; i++) {
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(new Vector3(center))
                    .setScale(0.15F + random.nextFloat() * 0.14F)
                    .color(FXColorFunction.constant(i % 3 == 0 ? ColorWrapper.WHITE : tint))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(Vector3.random(random).normalize().multiply(0.05 + random.nextDouble() * 0.13))
                    .setMaxAge(15 + random.nextInt(10));
        }

        // Project the star chart upright, facing the observer at the moment of completion.
        Vec3 view = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(center);
        Vec3 right = view.horizontalDistanceSqr() < 0.001 ? new Vec3(1, 0, 0) : new Vec3(view.z, 0, -view.x).normalize();
        double half = BaseConstellation.STAR_GRID_WIDTH_HEIGHT / 2.0;
        Map<StarLocation, Vector3> nodes = new HashMap<>();
        for (StarLocation star : constellation.getStars()) {
            Vector3 at = new Vector3(center.add(0, 1.55 + (half - star.y()) * 0.14, 0)
                    .add(right.scale((star.x() - half) * 0.14)));
            nodes.put(star, at);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE).spawn(at.copy())
                    .setScale(0.50F).color(FXColorFunction.constant(tint.brighter()))
                    .alpha(FXAlphaFunction.FADE_OUT).setMaxAge(50);
        }
        for (var edge : constellation.getStarConnections()) {
            beam(nodes.get(edge.getLeft()).copy(), nodes.get(edge.getRight()).copy(), tint, 0.10, 0.85F, 46);
        }
    }

    private static void beam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER).spawn(from)
                .setup(to, width, width).color(FXColorFunction.constant(color))
                .setAlpha(alpha).alpha(FXAlphaFunction.FADE_OUT).setMaxAge(lifetime);
    }
}
