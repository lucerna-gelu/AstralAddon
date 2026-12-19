package com.fly.astraladdon.client.sound;

import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
public final class ClientSoundsAA {
    private static long lastLockTick = Long.MIN_VALUE;
    private static long lastInsufficientTick = Long.MIN_VALUE;

    private ClientSoundsAA() {}

    public static void playPersonal(SoundEvent sound, float volume, float pitch) {
        if (!SoundsAA.ENABLED) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        client.getSoundManager().play(new SimpleSoundInstance(
                sound.getLocation(), SoundSource.PLAYERS, volume, pitch,
                SoundInstance.createUnseededRandom(), false, 0,
                SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
    }

    public static void playWorld(Vec3 pos, SoundEvent sound, float volume, float pitch) {
        if (!SoundsAA.ENABLED) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        level.playLocalSound(pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    public static void playTargetLock(float pitch) {
        if (!SoundsAA.ENABLED) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        if (now - lastLockTick < 3) return;
        lastLockTick = now;
        playPersonal(SoundsAA.TARGET_LOCK.get(), 0.42F, pitch);
    }

    public static void playInsufficient() {
        if (!SoundsAA.ENABLED) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        if (now - lastInsufficientTick < 15) return;
        lastInsufficientTick = now;
        playPersonal(SoundsAA.STELLAR_MANA_INSUFFICIENT.get(), 0.50F, 1.0F);
    }

    @Nullable
    public static TrackingSound startTracking(SoundEvent sound, Supplier<Vec3> positionSupplier,
                                              boolean looping, float targetVolume, float pitch,
                                              int fadeInTicks, int fadeOutTicks,
                                              @Nullable BooleanSupplier keepAlive) {
        if (!SoundsAA.ENABLED) return null;
        if (Minecraft.getInstance().level == null) return null;
        var instance = new TrackingSound(sound, positionSupplier, looping, targetVolume, pitch,
                fadeInTicks, fadeOutTicks, keepAlive);
        Minecraft.getInstance().getSoundManager().play(instance);
        return instance;
    }

    public static final class TrackingSound extends AbstractTickableSoundInstance {
        private final Supplier<Vec3> positionSupplier;
        private final float targetVolume;
        private final int fadeInTicks;
        private final int fadeOutTicks;
        @Nullable
        private final BooleanSupplier keepAlive;
        private int age;
        private int fadeOutRemaining = -1;

        private TrackingSound(SoundEvent sound, Supplier<Vec3> positionSupplier, boolean looping,
                              float targetVolume, float pitch, int fadeInTicks, int fadeOutTicks,
                              @Nullable BooleanSupplier keepAlive) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.positionSupplier = positionSupplier;
            this.targetVolume = targetVolume;
            this.fadeInTicks = fadeInTicks;
            this.fadeOutTicks = fadeOutTicks;
            this.keepAlive = keepAlive;
            this.looping = looping;
            this.delay = 0;
            this.attenuation = Attenuation.LINEAR;
            this.pitch = pitch;
            this.volume = fadeInTicks > 0 ? 0.01F : targetVolume;
            updatePosition();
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
            if (keepAlive != null && !keepAlive.getAsBoolean()) {
                fadeOut();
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
}
