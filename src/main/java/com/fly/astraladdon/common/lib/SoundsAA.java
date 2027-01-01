package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.network.SoundAAPlayPacket;
import com.fly.astraladdon.common.util.CooldownTracker;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class SoundsAA {

    public static final boolean ENABLED = true;

    public static final DeferredRegister<SoundEvent> SOUND_REGISTER =
            DeferredRegister.create(Registries.SOUND_EVENT, AstralAddon.MODID);

    // Radiance Prism
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BOLT_CAST = register("radiance_prism.bolt_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BOLT_HIT = register("radiance_prism.bolt_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BEAM_CHARGE = register("radiance_prism.beam_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BEAM_FOCUS = register("radiance_prism.beam_focus");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_TARGET_ACQUIRE = register("radiance_prism.target_acquire");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_TARGET_SWITCH = register("radiance_prism.target_switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BEAM_LOOP = register("radiance_prism.beam_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIANCE_BEAM_RELEASE = register("radiance_prism.beam_release");

    // Bottled Stars & Astral Veil
    public static final DeferredHolder<SoundEvent, SoundEvent> BOTTLED_STARS_RESCUE = register("bottled_stars.rescue");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOTTLED_STARS_SHOCKWAVE = register("bottled_stars.shockwave");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOTTLED_STARS_STAR_HIT = register("bottled_stars.star_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_VEIL_ABSORB = register("astral_veil.absorb");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_VEIL_DEFLECT = register("astral_veil.deflect");

    // Star Shield & Celestial Mantle
    public static final DeferredHolder<SoundEvent, SoundEvent> STAR_SHIELD_HIT = register("star_shield.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> STAR_SHIELD_BREAK = register("star_shield.break");
    public static final DeferredHolder<SoundEvent, SoundEvent> STAR_SHIELD_FULL = register("star_shield.full");
    public static final DeferredHolder<SoundEvent, SoundEvent> CELESTIAL_MANTLE_GUARD = register("celestial_mantle.guard");

    // Astral Shell
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_SHELL_EQUIP = register("astral_shell.equip");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_SHELL_ARMOR_INFUSE = register("astral_shell.armor_infuse");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_SHELL_ARMOR_RELEASE = register("astral_shell.armor_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_SHELL_MENDED = register("astral_shell.mended");

    // Astral Blade & Starlight Cache
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_RELEASE = register("astral_blade.release");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_FIRST_BIND = register("astral_blade.first_bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_RECALL_START = register("astral_blade.recall_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_STOW = register("astral_blade.stow");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_SLASH = register("astral_blade.slash");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_EVORSIO = register("astral_blade.evorsio");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_ARMARA = register("astral_blade.armara");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_AEVITAS = register("astral_blade.aevitas");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_LUCERNA = register("astral_blade.lucerna");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_FORNAX = register("astral_blade.fornax");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_OCTANS = register("astral_blade.octans");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_HOROLOGIUM = register("astral_blade.horologium");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_BOOTES = register("astral_blade.bootes");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_PELOTRIO = register("astral_blade.pelotrio");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_ECHO_SHATTER = register("astral_blade.echo_shatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_MINERALIS = register("astral_blade.mineralis");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_CLEAVE = register("astral_blade.cleave");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASTRAL_BLADE_RIFT = register("astral_blade.rift");
    public static final DeferredHolder<SoundEvent, SoundEvent> STARLIGHT_CACHE_OPEN = register("starlight_cache.open");

    // Stellar Mana & Shared UI
    public static final DeferredHolder<SoundEvent, SoundEvent> STELLAR_MANA_STAR_RESTORE = register("stellar_mana.star_restore");
    public static final DeferredHolder<SoundEvent, SoundEvent> STELLAR_MANA_GLIMMER_FULL = register("stellar_mana.glimmer_full");
    public static final DeferredHolder<SoundEvent, SoundEvent> STELLAR_MANA_INSUFFICIENT = register("stellar_mana.insufficient");
    public static final DeferredHolder<SoundEvent, SoundEvent> TARGET_LOCK = register("target_lock");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH_CONSTELLATION_DISSOLVE = register("death_constellation.dissolve");

    // Rainy Season
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_OPEN = register("rainy_season.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_CLOSE = register("rainy_season.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_RAIN_LOOP = register("rainy_season.rain_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_HIT = register("rainy_season.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_LOCK_CHARGE = register("rainy_season.lock_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_CAST = register("rainy_season.star_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_FALL = registerFixedRange("rainy_season.star_fall", 160.0F);
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_IMPACT = registerFixedRange("rainy_season.star_impact", 160.0F);
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_IMPACT_MACE = registerFixedRange("rainy_season.star_impact_mace", 160.0F);
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_IMPACT_THUNDER = registerFixedRange("rainy_season.star_impact_thunder", 160.0F);
    public static final DeferredHolder<SoundEvent, SoundEvent> RAINY_SEASON_STAR_IMPACT_TWINKLE = registerFixedRange("rainy_season.star_impact_twinkle", 160.0F);

    // Night Hunter Crown & Starlight Arrow
    public static final DeferredHolder<SoundEvent, SoundEvent> NIGHT_HUNTER_CROWN_MODE_SWITCH = register("night_hunter_crown.mode_switch");
    public static final DeferredHolder<SoundEvent, SoundEvent> NIGHT_HUNTER_CROWN_VOLLEY_LOOP = register("night_hunter_crown.volley_loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> STARLIGHT_ARROW_SHOOT = register("starlight_arrow.shoot");
    public static final DeferredHolder<SoundEvent, SoundEvent> STARLIGHT_ARROW_HIT = register("starlight_arrow.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> STARLIGHT_ARROW_DISSOLVE = register("starlight_arrow.dissolve");

    // Where Stars Return
    public static final DeferredHolder<SoundEvent, SoundEvent> WHERE_STARS_RETURN_GLIMMER = register("where_stars_return.glimmer");
    public static final DeferredHolder<SoundEvent, SoundEvent> WHERE_STARS_RETURN_STAR = register("where_stars_return.star");

    // Starblessed Ankh
    public static final DeferredHolder<SoundEvent, SoundEvent> STARBLESSED_ANKH_TRANSMUTE = register("starblessed_ankh.transmute");

    // Libra
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_WEIGH = register("libra.weigh");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_CAST = register("libra.cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_BALANCE = register("libra.balance");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_CHARGE = register("libra.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_CHARGE_CANCEL = register("libra.charge_cancel");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_VERDICT = register("libra.verdict");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_AFTERLIFE = register("libra.afterlife");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIBRA_INNOCENT = register("libra.innocent");

    // Guiding Star, Dimmed Star & Coronation
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_SUMMON = register("guiding_star.summon");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_STEP = register("guiding_star.step");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_COURTYARD = register("guiding_star.courtyard");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_WHISPER = register("guiding_star.whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_REALM = register("guiding_star.realm");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_WISH = register("guiding_star.wish");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_GRANT = register("guiding_star.grant");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_REJECT = register("guiding_star.reject");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_RETURN = register("guiding_star.return");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_DISSOLVE = register("guiding_star.dissolve");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUIDING_STAR_TOUCHDOWN = register("guiding_star.touchdown");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIMMED_STAR_AWAKEN = register("dimmed_star.awaken");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIMMED_STAR_LUMEN_ABSORB = register("dimmed_star.lumen_absorb");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIMMED_STAR_LUMEN_COMPLETE = register("dimmed_star.lumen_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIMMED_STAR_CONSTELLATION_CALL = register("dimmed_star.constellation_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> CORONATION_START = register("coronation.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> CORONATION_PILLAR_SEAT = register("coronation.pillar_seat");
    public static final DeferredHolder<SoundEvent, SoundEvent> CORONATION_CONVERGE = register("coronation.converge");
    public static final DeferredHolder<SoundEvent, SoundEvent> CORONATION_CLIMAX = register("coronation.climax");

    // Astral Phantasm
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECTRAL_ADAPT_STEP = register("spectral.adapt_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECTRAL_ADAPT_COMPLETE = register("spectral.adapt_complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPECTRAL_PHASE_PASS = register("spectral.phase_pass");

    private static final CooldownTracker INSUFFICIENT_COOLDOWN = new CooldownTracker();

    public static boolean isClientEnabled() {
        return ENABLED && ModConfigAA.soundsEnabled();
    }

    public static void play(Level level, double x, double y, double z,
                            DeferredHolder<SoundEvent, SoundEvent> sound, SoundSource source,
                            float pitch) {
        if (!ENABLED) return;
        SoundBindingsAA.SoundBinding binding = SoundBindingsAA.binding(sound.getId());
        if (binding.isDisabled()) return;

        if (binding instanceof SoundBindingsAA.SoundBinding.CustomOgg custom) {
            level.playSound(null, x, y, z, sound.get(), source, custom.resolveVolume(), custom.resolvePitch(pitch));
            return;
        }
        if (level instanceof ServerLevel serverLevel) {
            double range = Math.max(32.0D, sound.get().getRange(1.0F));
            PacketDistributor.sendToPlayersNear(serverLevel, null, x, y, z, range,
                    SoundAAPlayPacket.world(sound.getId(), source, x, y, z, pitch));
        }
    }

    public static void play(Level level, double x, double y, double z,
                            DeferredHolder<SoundEvent, SoundEvent> sound, SoundSource source,
                            float volume, float pitch) {
        play(level, x, y, z, sound, source, pitch);
    }

    public static void playPersonal(ServerPlayer player, DeferredHolder<SoundEvent, SoundEvent> sound,
                                    SoundSource source, float pitch) {
        if (!ENABLED) return;
        SoundBindingsAA.SoundBinding binding = SoundBindingsAA.binding(sound.getId());
        if (binding.isDisabled()) return;

        if (binding instanceof SoundBindingsAA.SoundBinding.CustomOgg custom) {
            player.playNotifySound(sound.get(), source, custom.resolveVolume(), custom.resolvePitch(pitch));
            return;
        }
        PacketDistributor.sendToPlayer(player, SoundAAPlayPacket.personal(sound.getId(), source, pitch));
    }

    public static void playPersonal(ServerPlayer player, DeferredHolder<SoundEvent, SoundEvent> sound,
                                    SoundSource source, float volume, float pitch) {
        playPersonal(player, sound, source, pitch);
    }

    public static void playInsufficient(ServerPlayer player) {
        if (!ENABLED) return;
        long now = player.serverLevel().getGameTime();
        if (!INSUFFICIENT_COOLDOWN.tryAcquire(player.getUUID(), now, 15)) return;
        playPersonal(player, STELLAR_MANA_INSUFFICIENT, SoundSource.PLAYERS, 1.0F);
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        INSUFFICIENT_COOLDOWN.remove(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        INSUFFICIENT_COOLDOWN.clear();
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_REGISTER.register(name, () -> SoundEvent.createVariableRangeEvent(AstralAddon.key(name)));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> registerFixedRange(String name, float range) {
        return SOUND_REGISTER.register(name, () -> SoundEvent.createFixedRangeEvent(AstralAddon.key(name), range));
    }
}
