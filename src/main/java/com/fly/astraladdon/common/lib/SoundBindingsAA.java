package com.fly.astraladdon.common.lib;

import hellfirepvp.astralsorcery.common.lib.SoundsAS;
import hellfirepvp.astralsorcery.common.sound.CategorizedSoundEvent;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Unified 3-state sound routing & loudness normalization registry for AstralAddon.
 *
 * Every SoundsAA event is explicitly bound here to one of three modes:
 *   1. composite(...)  - Staggered 1..N vanilla MC / Astral Sorcery layers with automatic RMS ceiling normalization.
 *   2. customOgg(...)  - Plays the addon's own .ogg via sounds.json with tier loudness & gain/pitch controls.
 *   3. disabled(...)   - Explicitly muted (no packets, no client playback, no missing-sound warnings).
 *
 * Switching any event between the three modes, tuning individual composite layers, changing playback mode
 * (one-shot / tracking / loop / crossfade loop), or adjusting loudness tier only requires editing this file.
 */
public final class SoundBindingsAA {
    private static final Logger LOGGER = LoggerFactory.getLogger(SoundBindingsAA.class);

    /**
     * Loudness tiers unify perceived volume across both Composite and CustomOgg bindings.
     * Custom .ogg assets must be offline-normalized to -16 LUFS (True Peak <= -1.0 dBTP) before import;
     * runtime playback then applies customOggBaseVolume * binding.gain * busGain (capped at ceiling).
     */
    public enum LoudnessTier {
        /** Subtle UI cues, target locks, gentle recovery & dissolve chimes. */
        UI_SUBTLE(0.55F, 0.45F, 1.0F, true),
        /** Continuous ambient / channel loops (rain curtain, prism beam). */
        AMBIENT_LOOP(0.65F, 0.55F, 1.0F, true),
        /** Frequent rapid combat hits, bolts, arrows, shield chips, debt weighing. */
        COMBAT_RAPID(0.70F, 0.62F, 1.0F, true),
        /** Standard abilities, constellation procs, curio triggers, chest openings. */
        ABILITY_STANDARD(0.85F, 0.75F, 1.0F, true),
        /** High-impact ultimates, rescues, heavy meteor strikes, first blade bind. */
        ULTIMATE_IMPACT(1.15F, 0.95F, 1.0F, true),
        /** Exempt from automatic loudness limiting (sacred rituals & celestial ceremonies). */
        CEREMONY_UNBOUNDED(Float.POSITIVE_INFINITY, 1.00F, 1.0F, false);

        private final float rmsCeiling;
        private final float customOggBaseVolume;
        private final float busGain;
        private final boolean normalized;

        LoudnessTier(float rmsCeiling, float customOggBaseVolume, float busGain, boolean normalized) {
            this.rmsCeiling = rmsCeiling;
            this.customOggBaseVolume = customOggBaseVolume;
            this.busGain = busGain;
            this.normalized = normalized;
        }

        public float rmsCeiling() {
            return rmsCeiling;
        }

        public float customOggBaseVolume() {
            return customOggBaseVolume;
        }

        public float busGain() {
            return busGain;
        }

        public boolean isNormalized() {
            return normalized;
        }
    }

    /** Declares how a sound binding is played at runtime; switchable per sound without editing callers. */
    public sealed interface PlaybackMode {
        record OneShot() implements PlaybackMode {}
        record TrackingOnce(int fadeInTicks, int fadeOutTicks) implements PlaybackMode {}
        record TrackingLoop(int fadeInTicks, int fadeOutTicks) implements PlaybackMode {}
        record CrossfadeLoop(int intervalTicks, int holdTicks, int fadeInTicks, int fadeOutTicks) implements PlaybackMode {}

        PlaybackMode ONE_SHOT = new OneShot();

        static PlaybackMode oneShot() {
            return ONE_SHOT;
        }

        static PlaybackMode trackingOnce(int fadeInTicks, int fadeOutTicks) {
            return new TrackingOnce(fadeInTicks, fadeOutTicks);
        }

        static PlaybackMode trackingLoop(int fadeInTicks, int fadeOutTicks) {
            return new TrackingLoop(fadeInTicks, fadeOutTicks);
        }

        static PlaybackMode crossfadeLoop(int intervalTicks, int holdTicks, int fadeInTicks, int fadeOutTicks) {
            return new CrossfadeLoop(intervalTicks, holdTicks, fadeInTicks, fadeOutTicks);
        }
    }

    /** A single audible component inside a Composite recipe. */
    public record Layer(Supplier<SoundEvent> sound, float volume, float pitch, int delayTicks) {}

    /** Resolved runtime layer after tier loudness normalization, gain, and pitch scaling. */
    public record ResolvedLayer(SoundEvent sound, float volume, float pitch, int delayTicks) {}

    /** Three-state binding for every SoundsAA event. */
    public sealed interface SoundBinding {
        PlaybackMode mode();

        default boolean isDisabled() {
            return this instanceof Disabled;
        }

        /** Explicitly muted. */
        record Disabled() implements SoundBinding {
            @Override
            public PlaybackMode mode() {
                return PlaybackMode.ONE_SHOT;
            }
        }

        /** Uses the addon's own .ogg registered under astraladdon:<id> in assets/astraladdon/sounds.json. */
        record CustomOgg(LoudnessTier tier, PlaybackMode mode, float gain, float pitchScale) implements SoundBinding {
            public float resolveVolume() {
                float raw = tier.customOggBaseVolume() * gain * tier.busGain();
                return tier.isNormalized() ? Mth.clamp(raw, 0.01F, tier.rmsCeiling()) : Math.max(0.01F, raw);
            }

            public float resolvePitch(float callerPitch) {
                float callerScale = Float.isFinite(callerPitch) && callerPitch > 0F
                        ? Mth.clamp(callerPitch, 0.5F, 2.0F) : 1.0F;
                return Mth.clamp(pitchScale * callerScale, 0.5F, 2.0F);
            }
        }

        /** Synthesizes 1..N existing vanilla Minecraft / Astral Sorcery sounds with automatic RMS normalization. */
        record Composite(LoudnessTier tier, PlaybackMode mode, float gain, float pitchScale,
                         List<Layer> layers, float normScale) implements SoundBinding {
            public float resolveLayerVolume(Layer layer) {
                float vol = layer.volume() * normScale * gain * tier.busGain();
                return Math.max(0.01F, vol);
            }

            public float resolveLayerPitch(Layer layer, float callerPitch) {
                float callerScale = Float.isFinite(callerPitch) && callerPitch > 0F
                        ? Mth.clamp(callerPitch, 0.5F, 2.0F) : 1.0F;
                return Mth.clamp(layer.pitch() * pitchScale * callerScale, 0.5F, 2.0F);
            }
        }
    }

    private static final SoundBinding DISABLED = new SoundBinding.Disabled();
    private static final Map<ResourceLocation, SoundBinding> BINDINGS = new HashMap<>();

    /** Internal 160m sub-layer SoundEvents referenced by RAINY_SEASON_STAR_IMPACT; excluded from coverage warnings. */
    private static final Set<ResourceLocation> INTERNAL_SUB_EVENTS = Set.of(
            SoundsAA.RAINY_SEASON_STAR_IMPACT_MACE.getId(),
            SoundsAA.RAINY_SEASON_STAR_IMPACT_THUNDER.getId(),
            SoundsAA.RAINY_SEASON_STAR_IMPACT_TWINKLE.getId()
    );

    static {
        // =====================================================================
        // 1. 星空法力与通用提示 (Stellar Mana & Shared UI)
        // =====================================================================
        composite(SoundsAA.STELLAR_MANA_STAR_RESTORE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.72F, 1.32F, 0),
                mc(SoundEvents.NOTE_BLOCK_CHIME, 0.38F, 1.50F, 1));
        composite(SoundsAA.STELLAR_MANA_GLIMMER_FULL, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.NOTE_BLOCK_CHIME, 0.35F, 1.75F, 0));
        composite(SoundsAA.STELLAR_MANA_INSUFFICIENT, LoudnessTier.UI_SUBTLE,
                as(SoundsAS.CRYSTAL_HIT, 0.55F, 0.72F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.35F, 0.65F, 1));
        disabled(SoundsAA.TARGET_LOCK);
        composite(SoundsAA.DEATH_CONSTELLATION_DISSOLVE, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.48F, 1.10F, 0));

        // =====================================================================
        // 2. 宿星 (Fated Star) & 星辉秘藏
        // =====================================================================
        composite(SoundsAA.ASTRAL_BLADE_RELEASE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.TRIDENT_RETURN, 0.68F, 1.35F, 0),
                as(SoundsAS.ILLUMINATION_WAND_LIGHT, 0.55F, 1.18F, 1));
        composite(SoundsAA.ASTRAL_BLADE_FIRST_BIND, LoudnessTier.ULTIMATE_IMPACT,
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.72F, 1.10F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.62F, 1.35F, 2));
        composite(SoundsAA.ASTRAL_BLADE_RECALL_START, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.TRIDENT_RETURN, 0.60F, 1.45F, 0));
        composite(SoundsAA.ASTRAL_BLADE_STOW, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.ILLUMINATION_WAND_UNHIGHLIGHT, 0.60F, 1.20F, 0),
                mc(SoundEvents.ARMOR_EQUIP_DIAMOND, 0.55F, 1.30F, 1));
        composite(SoundsAA.ASTRAL_BLADE_SLASH, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.PLAYER_ATTACK_SWEEP, 0.65F, 1.25F, 0),
                as(SoundsAS.CRYSTAL_HIT, 0.34F, 1.55F, 0));
        composite(SoundsAA.ASTRAL_BLADE_EVORSIO, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.MACE_SMASH_AIR, 0.65F, 1.28F, 0),
                as(SoundsAS.CRYSTAL_BREAK, 0.72F, 1.05F, 1));
        disabled(SoundsAA.ASTRAL_BLADE_ARMARA);
        composite(SoundsAA.ASTRAL_BLADE_AEVITAS, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.52F, 1.25F, 0));
        disabled(SoundsAA.ASTRAL_BLADE_LUCERNA);
        composite(SoundsAA.ASTRAL_BLADE_FORNAX, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.FIRECHARGE_USE, 0.72F, 1.12F, 0),
                as(SoundsAS.CRYSTAL_HIT, 0.42F, 1.30F, 1));
        composite(SoundsAA.ASTRAL_BLADE_OCTANS, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.TRIDENT_RIPTIDE_1, 0.58F, 1.25F, 0),
                mc(SoundEvents.CONDUIT_ACTIVATE, 0.42F, 1.35F, 1));
        composite(SoundsAA.ASTRAL_BLADE_HOROLOGIUM, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BELL_RESONATE, 0.48F, 0.72F, 0),
                mc(SoundEvents.CONDUIT_DEACTIVATE, 0.30F, 0.68F, 1),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.34F, 1.45F, 2));
        composite(SoundsAA.ASTRAL_BLADE_BOOTES, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.VAULT_EJECT_ITEM, 0.68F, 1.25F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 1.40F, 1));
        composite(SoundsAA.ASTRAL_BLADE_PELOTRIO, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.CRYSTAL_PLACE, 0.55F, 1.45F, 0));
        composite(SoundsAA.ASTRAL_BLADE_ECHO_SHATTER, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.GLASS_BREAK, 0.60F, 1.45F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 1.50F, 1));
        composite(SoundsAA.ASTRAL_BLADE_MINERALIS, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.CRYSTAL_PLACE, 0.72F, 1.15F, 0),
                mc(SoundEvents.VAULT_ACTIVATE, 0.55F, 1.25F, 1));
        composite(SoundsAA.ASTRAL_BLADE_CLEAVE, LoudnessTier.ULTIMATE_IMPACT,
                mc(SoundEvents.MACE_SMASH_GROUND, 0.72F, 1.18F, 0),
                mc(SoundEvents.TRIDENT_THUNDER, 0.38F, 1.48F, 0),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.58F, 1.24F, 1));
        composite(SoundsAA.ASTRAL_BLADE_RIFT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.ENDERMAN_TELEPORT, 0.42F, 1.42F, 0),
                mc(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.44F, 1.35F, 0));
        composite(SoundsAA.STARLIGHT_CACHE_OPEN, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.VAULT_OPEN_SHUTTER, 0.70F, 1.18F, 0),
                as(SoundsAS.ALTAR_CRAFT_FINISH, 0.52F, 1.25F, 1));

        // =====================================================================
        // 3. 瓶中繁星 & 星隐面纱 (Bottled Stars & Astral Veil)
        // =====================================================================
        composite(SoundsAA.BOTTLED_STARS_RESCUE, LoudnessTier.ULTIMATE_IMPACT,
                mc(SoundEvents.GLASS_BREAK, 0.75F, 1.22F, 0),
                mc(SoundEvents.TOTEM_USE, 0.62F, 1.15F, 1),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.65F, 1.18F, 2));
        composite(SoundsAA.BOTTLED_STARS_SHOCKWAVE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.INFUSER_CRAFT_START, 0.62F, 1.25F, 0),
                mc(SoundEvents.WIND_CHARGE_BURST, 0.62F, 1.22F, 0));
        composite(SoundsAA.BOTTLED_STARS_STAR_HIT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.52F, 1.48F, 0));
        composite(SoundsAA.ASTRAL_VEIL_ABSORB, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.LUMEN_TRANSFER, 0.60F, 0.92F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.48F, 0.88F, 1));
        composite(SoundsAA.ASTRAL_VEIL_DEFLECT, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BREEZE_DEFLECT, 0.78F, 1.25F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.52F, 1.50F, 1));

        // =====================================================================
        // 4. 星盾 & 天界纱衣 (Star Shield & Celestial Mantle)
        // =====================================================================
        composite(SoundsAA.STAR_SHIELD_HIT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.65F, 1.25F, 0),
                mc(SoundEvents.SHIELD_BLOCK, 0.45F, 1.35F, 0));
        disabled(SoundsAA.STAR_SHIELD_BREAK);
        composite(SoundsAA.STAR_SHIELD_FULL, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.ENCHANTMENT_TABLE_USE, 0.48F, 1.35F, 0),
                mc(SoundEvents.NOTE_BLOCK_CHIME, 0.42F, 1.45F, 1));
        composite(SoundsAA.CELESTIAL_MANTLE_GUARD, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.SCREEN_PERK_SEAL, 0.55F, 1.28F, 0));

        // =====================================================================
        // 5. 星界躯壳 (Astral Shell)
        // =====================================================================
        disabled(SoundsAA.ASTRAL_SHELL_EQUIP);
        composite(SoundsAA.ASTRAL_SHELL_ARMOR_INFUSE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.INFUSER_CRAFT_START, 0.65F, 1.18F, 0),
                mc(SoundEvents.SMITHING_TABLE_USE, 0.58F, 1.12F, 1),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.55F, 1.25F, 2));
        composite(SoundsAA.ASTRAL_SHELL_ARMOR_RELEASE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.ILLUMINATION_WAND_UNHIGHLIGHT, 0.58F, 1.10F, 0),
                mc(SoundEvents.ARMOR_EQUIP_DIAMOND, 0.70F, 0.92F, 1));
        disabled(SoundsAA.ASTRAL_SHELL_MENDED);

        // =====================================================================
        // 6. 霞光 (Afterglow / Radiance Prism)
        // =====================================================================
        composite(SoundsAA.RADIANCE_BOLT_CAST, LoudnessTier.COMBAT_RAPID,
                as(SoundsAS.ILLUMINATION_WAND_LIGHT, 0.52F, 1.45F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.45F, 1.60F, 0));
        composite(SoundsAA.RADIANCE_BOLT_HIT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.SHULKER_BULLET_HIT, 0.52F, 1.42F, 0),
                mc(SoundEvents.NOTE_BLOCK_BELL, 0.35F, 1.65F, 0));
        composite(SoundsAA.RADIANCE_BEAM_CHARGE, LoudnessTier.ABILITY_STANDARD,
                PlaybackMode.trackingOnce(2, 4), 1.0F, 1.0F,
                mc(SoundEvents.BEACON_ACTIVATE, 0.60F, 1.32F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.50F, 1.15F, 1));
        disabled(SoundsAA.RADIANCE_BEAM_FOCUS);
        composite(SoundsAA.RADIANCE_TARGET_ACQUIRE, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.55F, 1.58F, 0));
        composite(SoundsAA.RADIANCE_TARGET_SWITCH, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.52F, 1.72F, 0));
        composite(SoundsAA.RADIANCE_BEAM_LOOP, LoudnessTier.AMBIENT_LOOP,
                PlaybackMode.trackingLoop(5, 7), 1.0F, 1.0F,
                mc(SoundEvents.BEACON_AMBIENT, 0.72F, 1.38F, 0));
        composite(SoundsAA.RADIANCE_BEAM_RELEASE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.ILLUMINATION_WAND_UNHIGHLIGHT, 0.62F, 1.25F, 0));

        // =====================================================================
        // 7. 雨季 (Rainy Season)
        // =====================================================================
        composite(SoundsAA.RAINY_SEASON_OPEN, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.ARMOR_EQUIP_ELYTRA, 0.78F, 1.15F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.55F, 1.22F, 1));
        composite(SoundsAA.RAINY_SEASON_CLOSE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.SPYGLASS_STOP_USING, 0.62F, 1.05F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.35F, 1.10F, 1));
        // Vanilla weather.rain clips are ~2.0s with soft ends, so use CrossfadeLoop.
        // If replaced by a seamless custom .ogg later, simply switch to:
        //   customOgg(SoundsAA.RAINY_SEASON_RAIN_LOOP, LoudnessTier.AMBIENT_LOOP, PlaybackMode.trackingLoop(8, 10));
        composite(SoundsAA.RAINY_SEASON_RAIN_LOOP, LoudnessTier.AMBIENT_LOOP,
                PlaybackMode.crossfadeLoop(14, 24, 6, 8), 1.0F, 1.0F,
                mc(SoundEvents.WEATHER_RAIN, 0.40F, 1.12F, 0));
        composite(SoundsAA.RAINY_SEASON_HIT, LoudnessTier.COMBAT_RAPID,
                as(SoundsAS.CRYSTAL_STEP, 0.45F, 1.48F, 0));
        composite(SoundsAA.RAINY_SEASON_LOCK_CHARGE, LoudnessTier.ABILITY_STANDARD,
                PlaybackMode.trackingOnce(2, 4), 1.0F, 1.0F,
                mc(SoundEvents.BEACON_POWER_SELECT, 0.55F, 1.40F, 0));
        disabled(SoundsAA.RAINY_SEASON_STAR_CAST);
        composite(SoundsAA.RAINY_SEASON_STAR_FALL, LoudnessTier.ULTIMATE_IMPACT,
                PlaybackMode.trackingOnce(3, 3), 1.0F, 1.0F,
                aa(SoundsAA.RAINY_SEASON_STAR_FALL, 0.75F, 1.35F, 0));
        composite(SoundsAA.RAINY_SEASON_STAR_IMPACT, LoudnessTier.ULTIMATE_IMPACT,
                aa(SoundsAA.RAINY_SEASON_STAR_IMPACT_MACE, 0.85F, 0.95F, 0),
                aa(SoundsAA.RAINY_SEASON_STAR_IMPACT_THUNDER, 0.62F, 1.10F, 1),
                aa(SoundsAA.RAINY_SEASON_STAR_IMPACT_TWINKLE, 0.75F, 1.15F, 2));

        // =====================================================================
        // 8. 夜狩者头冠 & 星光箭 (Night Hunter's Diadem & Starlight Arrow)
        // =====================================================================
        composite(SoundsAA.NIGHT_HUNTER_CROWN_MODE_SWITCH, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.SPYGLASS_USE, 0.65F, 1.25F, 0),
                mc(SoundEvents.NOTE_BLOCK_BELL, 0.45F, 1.50F, 1));
        disabled(SoundsAA.NIGHT_HUNTER_CROWN_VOLLEY_LOOP);
        composite(SoundsAA.STARLIGHT_ARROW_SHOOT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.CROSSBOW_SHOOT, 0.65F, 1.32F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.38F, 1.65F, 0));
        composite(SoundsAA.STARLIGHT_ARROW_HIT, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.TRIDENT_HIT, 0.58F, 1.42F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.40F, 1.55F, 0));
        composite(SoundsAA.STARLIGHT_ARROW_DISSOLVE, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.38F, 1.55F, 0));

        // =====================================================================
        // 9. 星之所归 & 星佑十字章 (Where Stars Return & Starblessed Ankh)
        // =====================================================================
        composite(SoundsAA.WHERE_STARS_RETURN_GLIMMER, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 1.52F, 0));
        composite(SoundsAA.WHERE_STARS_RETURN_STAR, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.68F, 1.25F, 0),
                as(SoundsAS.ILLUMINATION_WAND_LIGHT, 0.55F, 1.22F, 1),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.52F, 1.50F, 2));
        composite(SoundsAA.STARBLESSED_ANKH_TRANSMUTE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BEACON_POWER_SELECT, 0.65F, 1.38F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.55F, 1.45F, 1));

        // =====================================================================
        // 10. 天秤座 (Libra)
        // =====================================================================
        composite(SoundsAA.LIBRA_WEIGH, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.BELL_BLOCK, 0.36F, 1.58F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.50F, 1.32F, 1));
        composite(SoundsAA.LIBRA_CAST, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BELL_BLOCK, 0.62F, 1.25F, 0),
                as(SoundsAS.ILLUMINATION_WAND_HIGHLIGHT, 0.55F, 1.20F, 1));
        composite(SoundsAA.LIBRA_BALANCE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BELL_RESONATE, 0.72F, 0.95F, 0),
                mc(SoundEvents.HEAVY_CORE_PLACE, 0.68F, 0.85F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.60F, 1.35F, 1));
        composite(SoundsAA.LIBRA_CHARGE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START, 0.78F, 1.02F, 0),
                mc(SoundEvents.BELL_RESONATE, 0.55F, 0.82F, 2));
        composite(SoundsAA.LIBRA_CHARGE_CANCEL, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.BEACON_DEACTIVATE, 0.48F, 1.30F, 0),
                as(SoundsAS.ILLUMINATION_WAND_UNHIGHLIGHT, 0.45F, 1.18F, 1));
        composite(SoundsAA.LIBRA_VERDICT, LoudnessTier.ULTIMATE_IMPACT,
                mc(SoundEvents.BELL_RESONATE, 0.90F, 0.68F, 0),
                mc(SoundEvents.TRIDENT_THUNDER, 0.60F, 1.05F, 1),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.82F, 1.02F, 2),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.70F, 1.40F, 4));
        composite(SoundsAA.LIBRA_AFTERLIFE, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.SOUL_ESCAPE, 0.72F, 1.08F, 0),
                mc(SoundEvents.BELL_BLOCK, 0.55F, 1.48F, 1));
        composite(SoundsAA.LIBRA_INNOCENT, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.ALLAY_THROW, 0.50F, 1.32F, 0),
                mc(SoundEvents.NOTE_BLOCK_CHIME, 0.42F, 1.50F, 1));

        // =====================================================================
        // 11. 黯淡之星 / 引导之星 / 加冕仪式 (CEREMONY_UNBOUNDED; switch any entry to customOgg when .ogg assets are added)
        // =====================================================================
        composite(SoundsAA.GUIDING_STAR_SUMMON, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_ACTIVATE, 0.80F, 1.15F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.85F, 1.20F, 1),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START, 0.55F, 1.10F, 1));
        composite(SoundsAA.GUIDING_STAR_STEP, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.35F, 1.00F, 0));
        composite(SoundsAA.GUIDING_STAR_COURTYARD, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_ACTIVATE, 0.85F, 1.20F, 0));
        composite(SoundsAA.GUIDING_STAR_WHISPER, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.68F, 1.00F, 0));
        composite(SoundsAA.GUIDING_STAR_REALM, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_AMBIENT, 0.85F, 1.25F, 0));
        composite(SoundsAA.GUIDING_STAR_WISH, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.85F, 1.35F, 0),
                mc(SoundEvents.BEACON_POWER_SELECT, 0.95F, 1.15F, 0));
        composite(SoundsAA.GUIDING_STAR_GRANT, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.TRIDENT_THUNDER, 0.55F, 1.45F, 0),
                mc(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.00F, 0.85F, 0),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.95F, 1.05F, 0));
        composite(SoundsAA.GUIDING_STAR_REJECT, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_HIT, 0.65F, 1.00F, 0));
        composite(SoundsAA.GUIDING_STAR_RETURN, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_DEACTIVATE, 0.75F, 1.30F, 0));
        composite(SoundsAA.GUIDING_STAR_DISSOLVE, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_DEACTIVATE, 0.75F, 1.35F, 0),
                mc(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.85F, 1.25F, 0));
        composite(SoundsAA.GUIDING_STAR_TOUCHDOWN, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.85F, 1.30F, 0));
        composite(SoundsAA.DIMMED_STAR_AWAKEN, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_POWER_SELECT, 0.85F, 1.20F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.85F, 1.25F, 1));
        composite(SoundsAA.DIMMED_STAR_LUMEN_ABSORB, LoudnessTier.UI_SUBTLE,
                mc(SoundEvents.AMETHYST_BLOCK_STEP, 0.35F, 1.00F, 0));
        composite(SoundsAA.DIMMED_STAR_LUMEN_COMPLETE, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.72F, 1.00F, 0));
        composite(SoundsAA.DIMMED_STAR_CONSTELLATION_CALL, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.78F, 1.00F, 0));
        composite(SoundsAA.CORONATION_START, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_ACTIVATE, 0.90F, 1.28F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.72F, 1.10F, 1));
        composite(SoundsAA.CORONATION_PILLAR_SEAT, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.85F, 1.00F, 0),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_START, 0.36F, 1.05F, 0));
        composite(SoundsAA.CORONATION_CONVERGE, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.BEACON_POWER_SELECT, 0.92F, 1.00F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.72F, 1.06F, 1));
        composite(SoundsAA.CORONATION_CLIMAX, LoudnessTier.CEREMONY_UNBOUNDED,
                mc(SoundEvents.TRIDENT_THUNDER, 0.72F, 1.35F, 0),
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 1.00F, 1.04F, 0),
                mc(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.70F, 0.92F, 1));

        // =====================================================================
        // 12. 星界虚影 (Astral Phantasm / Spectral Authority)
        // =====================================================================
        composite(SoundsAA.SPECTRAL_ADAPT_STEP, LoudnessTier.ABILITY_STANDARD,
                mc(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.56F, 1.24F, 0),
                mc(SoundEvents.CONDUIT_ACTIVATE, 0.34F, 1.48F, 1));
        composite(SoundsAA.SPECTRAL_ADAPT_COMPLETE, LoudnessTier.ABILITY_STANDARD,
                as(SoundsAS.ATTUNEMENT_ALTAR_ITEM_FINISH, 0.62F, 1.22F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.60F, 1.52F, 1),
                mc(SoundEvents.BEACON_POWER_SELECT, 0.44F, 1.38F, 2));
        composite(SoundsAA.SPECTRAL_PHASE_PASS, LoudnessTier.COMBAT_RAPID,
                mc(SoundEvents.SOUL_ESCAPE, 0.50F, 1.42F, 0),
                mc(SoundEvents.AMETHYST_BLOCK_CHIME, 0.36F, 1.68F, 0));
    }

    private SoundBindingsAA() {}

    public static SoundBinding binding(ResourceLocation id) {
        return BINDINGS.getOrDefault(id, DISABLED);
    }

    /**
     * Resolves a binding for a specific SoundEvent into concrete playable layers (normalized & pitch-scaled).
     * Returns an empty list for Disabled bindings.
     */
    public static List<ResolvedLayer> resolve(SoundEvent selfEvent, float callerPitch) {
        SoundBinding b = binding(selfEvent.getLocation());
        return switch (b) {
            case SoundBinding.Disabled ignored -> List.of();
            case SoundBinding.CustomOgg custom -> List.of(new ResolvedLayer(
                    selfEvent, custom.resolveVolume(), custom.resolvePitch(callerPitch), 0));
            case SoundBinding.Composite comp -> {
                if (comp.layers().isEmpty()) yield List.of();
                List<ResolvedLayer> out = new java.util.ArrayList<>(comp.layers().size());
                for (Layer layer : comp.layers()) {
                    out.add(new ResolvedLayer(
                            layer.sound().get(),
                            comp.resolveLayerVolume(layer),
                            comp.resolveLayerPitch(layer, callerPitch),
                            layer.delayTicks()));
                }
                yield out;
            }
        };
    }

    /** Verifies every registered SoundsAA event has an explicit entry in SoundBindingsAA. */
    public static void validateCoverage() {
        for (var entry : SoundsAA.SOUND_REGISTER.getEntries()) {
            ResourceLocation id = entry.getId();
            if (INTERNAL_SUB_EVENTS.contains(id)) continue;
            if (!BINDINGS.containsKey(id)) {
                LOGGER.warn("[AstralAddon] Unbound SoundsAA event '{}': add composite/customOgg/disabled in SoundBindingsAA.", id);
            }
        }
    }

    // ---- Registration helpers ----

    private static void disabled(DeferredHolder<SoundEvent, SoundEvent> holder) {
        BINDINGS.put(holder.getId(), DISABLED);
    }

    @SuppressWarnings("unused")
    private static void customOgg(DeferredHolder<SoundEvent, SoundEvent> holder, LoudnessTier tier) {
        customOgg(holder, tier, PlaybackMode.ONE_SHOT, 1.0F, 1.0F);
    }

    @SuppressWarnings("unused")
    private static void customOgg(DeferredHolder<SoundEvent, SoundEvent> holder, LoudnessTier tier, PlaybackMode mode) {
        customOgg(holder, tier, mode, 1.0F, 1.0F);
    }

    private static void customOgg(DeferredHolder<SoundEvent, SoundEvent> holder, LoudnessTier tier,
                                  PlaybackMode mode, float gain, float pitchScale) {
        BINDINGS.put(holder.getId(), new SoundBinding.CustomOgg(tier, mode, gain, pitchScale));
    }

    private static void composite(DeferredHolder<SoundEvent, SoundEvent> holder, LoudnessTier tier, Layer... layers) {
        composite(holder, tier, PlaybackMode.ONE_SHOT, 1.0F, 1.0F, layers);
    }

    private static void composite(DeferredHolder<SoundEvent, SoundEvent> holder, LoudnessTier tier,
                                  PlaybackMode mode, float gain, float pitchScale, Layer... layers) {
        List<Layer> list = List.of(layers);
        float normScale = computeRmsNormalization(tier, list);
        BINDINGS.put(holder.getId(), new SoundBinding.Composite(tier, mode, gain, pitchScale, list, normScale));
    }

    /**
     * Computes RMS energy ceiling scale so multi-layer stacks never blow past their tier's loudness ceiling.
     * Exempt when tier.isNormalized() == false (e.g., CEREMONY_UNBOUNDED).
     */
    private static float computeRmsNormalization(LoudnessTier tier, List<Layer> layers) {
        if (!tier.isNormalized() || layers.isEmpty()) return 1.0F;
        double sumSq = 0.0;
        for (Layer layer : layers) {
            sumSq += (double) layer.volume() * layer.volume();
        }
        double rms = Math.sqrt(sumSq);
        if (rms <= tier.rmsCeiling() || rms <= 1.0E-6) return 1.0F;
        return (float) (tier.rmsCeiling() / rms);
    }

    // ---- Layer constructors ----

    private static Layer mc(SoundEvent event, float volume, float pitch, int delayTicks) {
        return new Layer(() -> event, volume, pitch, delayTicks);
    }

    private static Layer mc(Holder<SoundEvent> holder, float volume, float pitch, int delayTicks) {
        return new Layer(holder::value, volume, pitch, delayTicks);
    }

    private static Layer aa(DeferredHolder<SoundEvent, SoundEvent> holder, float volume, float pitch, int delayTicks) {
        return new Layer(holder::get, volume, pitch, delayTicks);
    }

    private static Layer as(CategorizedSoundEvent event, float volume, float pitch, int delayTicks) {
        return new Layer(() -> event.sound().get(), volume, pitch, delayTicks);
    }
}
