package com.fly.astraladdon.client.sound;

import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
public final class RadianceBeamSound extends AbstractTickableSoundInstance {
    private final Supplier<Vec3> positionSupplier;
    private final float targetVolume;
    private final int fadeInTicks;
    private final int fadeOutTicks;
    private int age;
    private int fadeOutRemaining = -1;

    private RadianceBeamSound(SoundEvent sound, Supplier<Vec3> positionSupplier, boolean looping,
                              float targetVolume, int fadeInTicks, int fadeOutTicks) {
        super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.positionSupplier = positionSupplier;
        this.targetVolume = targetVolume;
        this.fadeInTicks = fadeInTicks;
        this.fadeOutTicks = fadeOutTicks;
        this.looping = looping;
        this.delay = 0;
        this.attenuation = Attenuation.LINEAR;
        this.pitch = 1.0F;
        this.volume = fadeInTicks > 0 ? 0.01F : targetVolume;
        updatePosition();
    }

    public static RadianceBeamSound startCharge(Supplier<Vec3> positionSupplier) {
        if (!SoundsAA.ENABLED) return null;
        RadianceBeamSound sound = new RadianceBeamSound(
                SoundsAA.RADIANCE_BEAM_CHARGE.get(), positionSupplier, false, 0.78F, 2, 4);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }

    public static RadianceBeamSound startLoop(Supplier<Vec3> positionSupplier) {
        if (!SoundsAA.ENABLED) return null;
        RadianceBeamSound sound = new RadianceBeamSound(
                SoundsAA.RADIANCE_BEAM_LOOP.get(), positionSupplier, true, 0.72F, 5, 7);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }

    public void fadeOut() {
        if (fadeOutRemaining < 0) {
            fadeOutRemaining = Math.max(1, fadeOutTicks);
        }
    }

    public void stopImmediately() {
        stop();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (Minecraft.getInstance().level == null) {
            stop();
            return;
        }
        age++;
        updatePosition();
        if (fadeOutRemaining >= 0) {
            fadeOutRemaining--;
            if (fadeOutRemaining <= 0) {
                stop();
                return;
            }
            float out = (float) fadeOutRemaining / Math.max(1, fadeOutTicks);
            this.volume = Math.max(0.001F, targetVolume * out);
            return;
        }
        float in = fadeInTicks > 0 ? Mth.clamp((float) age / fadeInTicks, 0.05F, 1.0F) : 1.0F;
        this.volume = targetVolume * in;
    }

    private void updatePosition() {
        Vec3 pos = positionSupplier.get();
        if (pos != null) {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
        }
    }
}
