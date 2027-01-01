package com.fly.astraladdon.client.sound;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.SoundBindingsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.util.CooldownTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class ClientSoundsAA {

    private static final int MAX_PENDING = 128;
    private static final List<PendingClientSound> PENDING = new ArrayList<>();

    private static ClientLevel activeLevel;
    private static long lastLockTick = CooldownTracker.UNSET;
    private static long lastInsufficientTick = CooldownTracker.UNSET;

    public static void playNetworkPersonal(ResourceLocation soundId, SoundSource source, float pitch) {
        SoundEvent self = BuiltInRegistries.SOUND_EVENT.get(soundId);
        if (self == null) return;
        playPersonalInternal(self, source, pitch);
    }

    public static void playNetworkWorld(ResourceLocation soundId, SoundSource source, Vec3 pos, float pitch) {
        SoundEvent self = BuiltInRegistries.SOUND_EVENT.get(soundId);
        if (self == null) return;
        playWorldInternal(pos, self, source, pitch);
    }

    public static void playPersonal(SoundEvent sound, float pitch) {
        playPersonalInternal(sound, SoundSource.PLAYERS, pitch);
    }

    public static void playWorld(Vec3 pos, SoundEvent sound, float pitch) {
        playWorldInternal(pos, sound, SoundSource.PLAYERS, pitch);
    }

    public static void playTargetLock(float pitch) {
        if (!SoundsAA.isClientEnabled()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        if (!CooldownTracker.ready(now, lastLockTick, 3)) return;
        lastLockTick = now;
        playPersonal(SoundsAA.TARGET_LOCK.get(), pitch);
    }

    public static void playInsufficient() {
        if (!SoundsAA.isClientEnabled()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        if (!CooldownTracker.ready(now, lastInsufficientTick, 15)) return;
        lastInsufficientTick = now;
        playPersonal(SoundsAA.STELLAR_MANA_INSUFFICIENT.get(), 1.0F);
    }

    public static void clear() {
        PENDING.clear();
        activeLevel = null;
        lastLockTick = CooldownTracker.UNSET;
        lastInsufficientTick = CooldownTracker.UNSET;
    }

    @Nullable
    public static TrackingSound startTracking(SoundEvent sound, Supplier<Vec3> positionSupplier,
                                              boolean defaultLooping, float pitch,
                                              int defaultFadeInTicks, int defaultFadeOutTicks,
                                              @Nullable BooleanSupplier keepAlive) {
        if (!SoundsAA.isClientEnabled()) return null;
        if (Minecraft.getInstance().level == null) return null;
        SoundBindingsAA.SoundBinding binding = SoundBindingsAA.binding(sound.getLocation());
        if (binding.isDisabled()) return null;
        List<SoundBindingsAA.ResolvedLayer> layers = SoundBindingsAA.resolve(sound, pitch);
        if (layers.isEmpty()) return null;

        boolean looping = defaultLooping;
        int fadeIn = defaultFadeInTicks;
        int fadeOut = defaultFadeOutTicks;
        SoundBindingsAA.PlaybackMode mode = binding.mode();
        if (mode instanceof SoundBindingsAA.PlaybackMode.TrackingLoop tl) {
            looping = true;
            fadeIn = tl.fadeInTicks();
            fadeOut = tl.fadeOutTicks();
        } else if (mode instanceof SoundBindingsAA.PlaybackMode.TrackingOnce to) {
            looping = false;
            fadeIn = to.fadeInTicks();
            fadeOut = to.fadeOutTicks();
        } else if (mode instanceof SoundBindingsAA.PlaybackMode.CrossfadeLoop cf) {
            looping = false;
            fadeIn = cf.fadeInTicks();
            fadeOut = cf.fadeOutTicks();
        }

        SoundBindingsAA.ResolvedLayer primary = layers.getFirst();
        List<SoundBindingsAA.ResolvedLayer> extras = layers.size() > 1 ? layers.subList(1, layers.size()) : null;
        String subtitleKey = resolveSubtitleKey(sound.getLocation());
        TrackingSound instance = new TrackingSound(primary.sound(), positionSupplier, looping,
                primary.volume(), primary.pitch(), fadeIn, fadeOut, keepAlive, extras, subtitleKey);
        Minecraft.getInstance().getSoundManager().play(instance);
        if (extras != null) {
            Vec3 pos = positionSupplier.get();
            if (pos != null) {
                for (SoundBindingsAA.ResolvedLayer extra : extras) {
                    if (extra.delayTicks() <= 0) {
                        playSubtitledWorld(pos, extra.sound(), SoundSource.PLAYERS,
                                extra.volume(), extra.pitch(), null);
                    }
                }
            }
        }
        return instance;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != activeLevel) {
            activeLevel = client.level;
            PENDING.clear();
            lastLockTick = CooldownTracker.UNSET;
            lastInsufficientTick = CooldownTracker.UNSET;
        }
        if (activeLevel == null || client.isPaused() || PENDING.isEmpty()) return;
        Iterator<PendingClientSound> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingClientSound pending = it.next();
            if (--pending.ticksRemaining <= 0) {
                it.remove();
                if (pending.pos == null) {
                    playSubtitledPersonal(pending.layer.sound(), pending.source,
                            pending.layer.volume(), pending.layer.pitch(), pending.subtitleKey);
                } else {
                    playSubtitledWorld(pending.pos, pending.layer.sound(), pending.source,
                            pending.layer.volume(), pending.layer.pitch(), pending.subtitleKey);
                }
            }
        }
    }

    @Nullable
    static String resolveSubtitleKey(ResourceLocation addonEventId) {
        String key = "subtitle." + addonEventId.getNamespace() + "." + addonEventId.getPath();
        return I18n.exists(key) ? key : null;
    }

    static void playSubtitledPersonal(SoundEvent event, SoundSource source, float volume, float pitch,
                                      @Nullable String subtitleKey) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        client.getSoundManager().play(new SubtitledSoundInstance(
                event.getLocation(), source, volume, pitch,
                SoundInstance.Attenuation.NONE, 0.0D, 0.0D, 0.0D, true, subtitleKey));
    }

    static void playSubtitledWorld(Vec3 pos, SoundEvent event, SoundSource source, float volume, float pitch,
                                   @Nullable String subtitleKey) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        client.getSoundManager().play(new SubtitledSoundInstance(
                event.getLocation(), source, volume, pitch,
                SoundInstance.Attenuation.LINEAR, pos.x, pos.y, pos.z, false, subtitleKey));
    }

    private static void playPersonalInternal(SoundEvent sound, SoundSource source, float pitch) {
        if (!SoundsAA.isClientEnabled()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        List<SoundBindingsAA.ResolvedLayer> layers = SoundBindingsAA.resolve(sound, pitch);
        if (layers.isEmpty()) return;
        String primarySubtitle = resolveSubtitleKey(sound.getLocation());
        for (int i = 0; i < layers.size(); i++) {
            SoundBindingsAA.ResolvedLayer layer = layers.get(i);
            String sub = i == 0 ? primarySubtitle : null;
            if (layer.delayTicks() <= 0) {
                playSubtitledPersonal(layer.sound(), source, layer.volume(), layer.pitch(), sub);
            } else if (PENDING.size() < MAX_PENDING) {
                PENDING.add(new PendingClientSound(null, source, layer, sub, layer.delayTicks()));
            }
        }
    }

    private static void playWorldInternal(Vec3 pos, SoundEvent sound, SoundSource source, float pitch) {
        if (!SoundsAA.isClientEnabled()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        List<SoundBindingsAA.ResolvedLayer> layers = SoundBindingsAA.resolve(sound, pitch);
        if (layers.isEmpty()) return;
        String primarySubtitle = resolveSubtitleKey(sound.getLocation());
        for (int i = 0; i < layers.size(); i++) {
            SoundBindingsAA.ResolvedLayer layer = layers.get(i);
            String sub = i == 0 ? primarySubtitle : null;
            if (layer.delayTicks() <= 0) {
                playSubtitledWorld(pos, layer.sound(), source, layer.volume(), layer.pitch(), sub);
            } else if (PENDING.size() < MAX_PENDING) {
                PENDING.add(new PendingClientSound(pos, source, layer, sub, layer.delayTicks()));
            }
        }
    }

    public static class TrackingSound extends AbstractTickableSoundInstance {

        private final Supplier<Vec3> positionSupplier;
        private final float targetVolume;
        private final int fadeInTicks;
        private final int fadeOutTicks;
        @Nullable
        private final BooleanSupplier keepAlive;
        @Nullable
        private final List<SoundBindingsAA.ResolvedLayer> extraLayers;
        @Nullable
        private final String subtitleKey;
        private int age;
        private int fadeOutRemaining = -1;

        private TrackingSound(SoundEvent sound, Supplier<Vec3> positionSupplier, boolean looping,
                              float targetVolume, float pitch, int fadeInTicks, int fadeOutTicks,
                              @Nullable BooleanSupplier keepAlive,
                              @Nullable List<SoundBindingsAA.ResolvedLayer> extraLayers,
                              @Nullable String subtitleKey) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());

            this.positionSupplier = positionSupplier;
            this.targetVolume = targetVolume;
            this.fadeInTicks = fadeInTicks;
            this.fadeOutTicks = fadeOutTicks;
            this.keepAlive = keepAlive;
            this.extraLayers = extraLayers;
            this.subtitleKey = subtitleKey;
            this.looping = looping;
            this.delay = 0;
            this.attenuation = Attenuation.LINEAR;
            this.pitch = pitch;
            this.volume = fadeInTicks > 0 ? 0.01F : targetVolume;
            this.updatePosition();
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
            if (this.keepAlive != null && !this.keepAlive.getAsBoolean()) {
                this.fadeOut();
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
                        playSubtitledWorld(new Vec3(this.x, this.y, this.z), extra.sound(), SoundSource.PLAYERS,
                                extra.volume(), extra.pitch(), null);
                    }
                }
            }
            float in = this.fadeInTicks > 0 ? Mth.clamp((float) this.age / this.fadeInTicks, 0.05F, 1.0F) : 1.0F;
            this.volume = this.targetVolume * in;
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

    private static class PendingClientSound {

        @Nullable
        final Vec3 pos;
        final SoundSource source;
        final SoundBindingsAA.ResolvedLayer layer;
        @Nullable
        final String subtitleKey;
        int ticksRemaining;

        PendingClientSound(@Nullable Vec3 pos, SoundSource source, SoundBindingsAA.ResolvedLayer layer,
                           @Nullable String subtitleKey, int ticksRemaining) {
            this.pos = pos;
            this.source = source;
            this.layer = layer;
            this.subtitleKey = subtitleKey;
            this.ticksRemaining = ticksRemaining;
        }
    }

    // Plays an underlying audio asset while overriding only the subtitle shown in Minecraft's
    // SubtitleOverlay (null suppresses secondary composite layers).
    private static class SubtitledSoundInstance extends AbstractSoundInstance {

        @Nullable
        private final String subtitleKey;

        private SubtitledSoundInstance(ResourceLocation location, SoundSource source, float volume, float pitch,
                                       Attenuation attenuation, double x, double y, double z,
                                       boolean relative, @Nullable String subtitleKey) {
            super(location, source, SoundInstance.createUnseededRandom());

            this.volume = volume;
            this.pitch = pitch;
            this.x = x;
            this.y = y;
            this.z = z;
            this.looping = false;
            this.delay = 0;
            this.attenuation = attenuation;
            this.relative = relative;
            this.subtitleKey = subtitleKey;
        }

        @Override
        @Nullable
        public WeighedSoundEvents resolve(SoundManager soundManager) {
            WeighedSoundEvents resolved = super.resolve(soundManager);
            if (resolved == null) return null;
            return new WeighedSoundEvents(this.location, this.subtitleKey);
        }
    }
}
