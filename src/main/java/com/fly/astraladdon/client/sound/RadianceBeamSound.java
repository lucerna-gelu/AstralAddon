package com.fly.astraladdon.client.sound;

import com.fly.astraladdon.common.lib.SoundBindingsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
public class RadianceBeamSound extends AbstractTickableSoundInstance {

    private final Supplier<Vec3> positionSupplier;
    private final float targetVolume;
    private final int fadeInTicks;
    private final int fadeOutTicks;
    @Nullable
    private final List<SoundBindingsAA.ResolvedLayer> extraLayers;
    @Nullable
    private final String subtitleKey;
    private int age;
    private int fadeOutRemaining = -1;

    private RadianceBeamSound(SoundEvent sound, Supplier<Vec3> positionSupplier, boolean looping,
                              float targetVolume, float pitch, int fadeInTicks, int fadeOutTicks,
                              @Nullable List<SoundBindingsAA.ResolvedLayer> extraLayers,
                              @Nullable String subtitleKey) {
        super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());

        this.positionSupplier = positionSupplier;
        this.targetVolume = targetVolume;
        this.fadeInTicks = fadeInTicks;
        this.fadeOutTicks = fadeOutTicks;
        this.extraLayers = extraLayers;
        this.subtitleKey = subtitleKey;
        this.looping = looping;
        this.delay = 0;
        this.attenuation = Attenuation.LINEAR;
        this.pitch = pitch;
        this.volume = fadeInTicks > 0 ? 0.01F : targetVolume;
        this.updatePosition();
    }

    @Nullable
    public static RadianceBeamSound startCharge(Supplier<Vec3> positionSupplier) {
        return start(SoundsAA.RADIANCE_BEAM_CHARGE.get(), positionSupplier, false, 2, 4);
    }

    @Nullable
    public static RadianceBeamSound startLoop(Supplier<Vec3> positionSupplier) {
        return start(SoundsAA.RADIANCE_BEAM_LOOP.get(), positionSupplier, true, 5, 7);
    }

    public void fadeOut() {
        if (this.fadeOutRemaining < 0) {
            this.fadeOutRemaining = Math.max(1, this.fadeOutTicks);
        }
    }

    public void stopImmediately() {
        this.stop();
    }

    @Override
    @Nullable
    public WeighedSoundEvents resolve(SoundManager soundManager) {
        WeighedSoundEvents resolved = super.resolve(soundManager);
        if (resolved == null) return null;
        return new WeighedSoundEvents(this.location, this.subtitleKey);
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            this.stop();
            return;
        }
        this.age++;
        this.updatePosition();
        if (this.fadeOutRemaining >= 0) {
            this.fadeOutRemaining--;
            if (this.fadeOutRemaining <= 0) {
                this.stop();
                return;
            }
            float out = (float) this.fadeOutRemaining / Math.max(1, this.fadeOutTicks);
            this.volume = Math.max(0.001F, this.targetVolume * out);
            return;
        }
        if (this.extraLayers != null) {
            for (SoundBindingsAA.ResolvedLayer extra : this.extraLayers) {
                if (extra.delayTicks() == this.age) {
                    ClientSoundsAA.playSubtitledWorld(new Vec3(this.x, this.y, this.z), extra.sound(),
                            SoundSource.PLAYERS, extra.volume(), extra.pitch(), null);
                }
            }
        }
        float in = this.fadeInTicks > 0 ? Mth.clamp((float) this.age / this.fadeInTicks, 0.05F, 1.0F) : 1.0F;
        this.volume = this.targetVolume * in;
    }

    @Nullable
    private static RadianceBeamSound start(SoundEvent event, Supplier<Vec3> positionSupplier,
                                           boolean defaultLooping, int defaultFadeIn, int defaultFadeOut) {
        if (!SoundsAA.isClientEnabled()) return null;
        SoundBindingsAA.SoundBinding binding = SoundBindingsAA.binding(event.getLocation());
        if (binding.isDisabled()) return null;
        List<SoundBindingsAA.ResolvedLayer> layers = SoundBindingsAA.resolve(event, 1.0F);
        if (layers.isEmpty()) return null;

        boolean looping = defaultLooping;
        int fadeIn = defaultFadeIn;
        int fadeOut = defaultFadeOut;
        if (binding.mode() instanceof SoundBindingsAA.PlaybackMode.TrackingLoop tl) {
            looping = true;
            fadeIn = tl.fadeInTicks();
            fadeOut = tl.fadeOutTicks();
        } else if (binding.mode() instanceof SoundBindingsAA.PlaybackMode.TrackingOnce to) {
            looping = false;
            fadeIn = to.fadeInTicks();
            fadeOut = to.fadeOutTicks();
        }

        SoundBindingsAA.ResolvedLayer primary = layers.getFirst();
        List<SoundBindingsAA.ResolvedLayer> extras = layers.size() > 1 ? layers.subList(1, layers.size()) : null;
        String subtitleKey = ClientSoundsAA.resolveSubtitleKey(event.getLocation());
        RadianceBeamSound sound = new RadianceBeamSound(
                primary.sound(), positionSupplier, looping, primary.volume(), primary.pitch(),
                fadeIn, fadeOut, extras, subtitleKey);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }

    private void updatePosition() {
        Vec3 pos = this.positionSupplier.get();
        if (pos != null) {
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
        }
    }
}
