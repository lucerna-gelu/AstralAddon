package com.fly.astraladdon.common;

import com.fly.astraladdon.common.authority.AuthorityRegistry;
import com.fly.astraladdon.common.command.CommandsAA;
import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.entity.AstralBladeCombat;
import com.fly.astraladdon.common.entity.AstralBladeTreasure;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.fly.astraladdon.common.event.handler.AstralVeilHandler;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.fly.astraladdon.common.event.handler.DeathConstellationHandler;
import com.fly.astraladdon.common.event.handler.LibraHandler;
import com.fly.astraladdon.common.event.handler.NightHunterCrownHandler;
import com.fly.astraladdon.common.event.handler.StarShieldHandler;
import com.fly.astraladdon.common.event.handler.StarblessedAnkhHandler;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.event.handler.WhereStarsReturnHandler;
import com.fly.astraladdon.common.guidingstar.GuidingStarCoronationHelper;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.guidingstar.WishCeremonyRegistry;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.lib.DataMapsAA;
import com.fly.astraladdon.common.lib.SoundBindingsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.NetworkRegistryAA;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.registry.RegistryBootstrap;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.fly.astraladdon.common.visual.AstralVeilImpact;
import com.fly.astraladdon.common.visual.BladeAttunementFinish;
import com.fly.astraladdon.common.visual.BladeLucernaTargets;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import com.fly.astraladdon.common.visual.BottledStarsEffect;
import com.fly.astraladdon.common.visual.CelestialMantleGuard;
import com.fly.astraladdon.common.visual.DeathConstellationEffect;
import com.fly.astraladdon.common.visual.LibraEffect;
import com.fly.astraladdon.common.visual.RadianceBeamEffect;
import com.fly.astraladdon.common.visual.RadianceBoltImpact;
import com.fly.astraladdon.common.visual.RainySeasonEffect;
import com.fly.astraladdon.common.visual.SpectralEffect;
import com.fly.astraladdon.common.visual.StarShieldImpact;
import com.fly.astraladdon.common.visual.StarblessedAnkhEffect;
import com.fly.astraladdon.common.visual.StarlightArrowEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public class CommonProxy {

    public static void initialize(IEventBus modBus) {
        RegistryBootstrap.register(modBus);
        modBus.addListener(CommonProxy::onCommonSetup);
        modBus.addListener(NetworkRegistryAA::register);
        modBus.addListener(DataMapsAA::register);
        registerGameEvents(NeoForge.EVENT_BUS);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            VisualEffectTypes.register(BladeVisualEffect.TYPE);
            VisualEffectTypes.register(BladeAttunementFinish.TYPE);
            VisualEffectTypes.register(BladeLucernaTargets.TYPE);
            VisualEffectTypes.register(BottledStarsEffect.TYPE);
            VisualEffectTypes.register(StarShieldImpact.TYPE);
            VisualEffectTypes.register(AstralVeilImpact.TYPE);
            VisualEffectTypes.register(CelestialMantleGuard.TYPE);
            VisualEffectTypes.register(StellarManaSpendEffect.TYPE);
            VisualEffectTypes.register(RadianceBeamEffect.TYPE);
            VisualEffectTypes.register(RadianceBoltImpact.TYPE);
            VisualEffectTypes.register(DeathConstellationEffect.TYPE);
            VisualEffectTypes.register(RainySeasonEffect.TYPE);
            VisualEffectTypes.register(StarlightArrowEffect.TYPE);
            VisualEffectTypes.register(StarblessedAnkhEffect.TYPE);
            VisualEffectTypes.register(LibraEffect.TYPE);
            VisualEffectTypes.register(SpectralEffect.TYPE);
            AuthorityRegistry.register(Sovereign.AUTHORITY);
            AuthorityRegistry.register(SpectralAuthority.AUTHORITY);
            WishCeremonyRegistry.register(GuidingStarCoronationHelper.CEREMONY);
            SoundBindingsAA.validateCoverage();
        });
    }

    private static void registerGameEvents(IEventBus bus) {
        bus.addListener(CommandsAA::onRegisterCommands);
        bus.addListener(CreativeEquipmentRules::onPlayerLogin);

        bus.addListener(AstralBladeHandler::onAltarStart);
        bus.addListener(AstralBladeHandler::onPlayerTick);
        bus.addListener(EventPriority.LOWEST, AstralBladeHandler::onBladeToss);
        bus.addListener(EventPriority.LOWEST, BladeAttunementPerks::onPlayerLogin);
        bus.addListener(AstralBladeCombat::pierceArmor);
        bus.addListener(AstralBladeCombat::showArmorPierce);
        bus.addListener(AstralBladeCombat::recordOwnerAssist);
        bus.addListener(AstralBladeCombat::tickCombatEffects);
        bus.addListener(AstralBladeCombat::onPlayerLogout);
        bus.addListener(AstralBladeCombat::onLevelUnload);
        bus.addListener(AstralBladeCombat::onServerStopping);
        bus.addListener(AstralBladeTreasure::clearLegacyGlow);
        bus.addListener(EventPriority.LOWEST, AstralBladeCombat::dropTreasure);

        bus.addListener(EventPriority.LOWEST, DeathConstellationHandler::onLivingDeath);
        bus.addListener(WhereStarsReturnHandler::onPlayerTick);
        bus.addListener(WhereStarsReturnHandler::onPlayerLogout);
        bus.addListener(WhereStarsReturnHandler::onPlayerChangedDimension);
        bus.addListener(WhereStarsReturnHandler::onPlayerRespawn);
        bus.addListener(WhereStarsReturnHandler::onServerStopping);

        bus.addListener(StellarManaHandler::onPlayerTick);
        bus.addListener(StellarManaHandler::onPlayerLogout);
        bus.addListener(StellarManaHandler::onServerStopping);
        bus.addListener(EventPriority.LOW, StellarManaHandler::onDamageTaken);
        bus.addListener(StellarManaHandler::onDamageDealt);

        bus.addListener(StarShieldHandler::onPlayerTick);
        bus.addListener(EventPriority.LOWEST, StarShieldHandler::onDamage);
        bus.addListener(AstralShellHandler::onPlayerTick);
        bus.addListener(AstralShellHandler::onEquipmentChange);
        bus.addListener(AstralVeilHandler::onPlayerTick);
        bus.addListener(EventPriority.HIGHEST, AstralVeilHandler::onProjectileImpact);
        bus.addListener(EventPriority.HIGHEST, AstralVeilHandler::onIncomingDamage);

        bus.addListener(BottledStarsHandler::onLevelTick);
        bus.addListener(BottledStarsHandler::onLevelUnload);
        bus.addListener(BottledStarsHandler::onServerStopping);

        bus.addListener(RainySeasonCombat::onPlayerTick);
        bus.addListener(RainySeasonCombat::onPlayerLogout);
        bus.addListener(RainySeasonCombat::onPlayerChangedDimension);
        bus.addListener(RainySeasonCombat::onPlayerRespawn);
        bus.addListener(RainySeasonCombat::onLevelTick);
        bus.addListener(RainySeasonCombat::onLevelUnload);
        bus.addListener(RainySeasonCombat::onServerStopping);

        bus.addListener(EventPriority.LOW, NightHunterCrownHandler::onGetProjectile);
        bus.addListener(NightHunterCrownHandler::onPlayerTick);

        bus.addListener(EventPriority.HIGH, LibraHandler::onIncomingDamage);
        bus.addListener(LibraHandler::onDamageDealt);
        bus.addListener(LibraCombat::onPlayerTick);
        bus.addListener(LibraCombat::onLevelTick);
        bus.addListener(LibraCombat::onLivingDeath);
        bus.addListener(LibraCombat::onPlayerLogout);
        bus.addListener(LibraCombat::onPlayerChangedDimension);
        bus.addListener(LibraCombat::onPlayerRespawn);
        bus.addListener(LibraCombat::onLevelUnload);
        bus.addListener(LibraCombat::onServerStopping);

        bus.addListener(GuidingStarRitual::onLevelTick);
        bus.addListener(EventPriority.HIGHEST, GuidingStarRitual::onIncomingDamage);
        bus.addListener(GuidingStarRitual::onPlayerLogout);
        bus.addListener(GuidingStarRitual::onPlayerChangedDimension);
        bus.addListener(GuidingStarRitual::onPlayerRespawn);
        bus.addListener(GuidingStarRitual::onLevelUnload);
        bus.addListener(GuidingStarRitual::onServerStopping);

        bus.addListener(EventPriority.HIGHEST, SpectralAuthority::onIncomingDamage);
        bus.addListener(SpectralAuthority::onKnockback);
        bus.addListener(EventPriority.LOWEST, SpectralAuthority::onExplosionKnockback);
        bus.addListener(SpectralAuthority::onPlayerTick);
        bus.addListener(SpectralAuthority::onPlayerLogin);
        bus.addListener(SpectralAuthority::onPlayerLogout);
        bus.addListener(SpectralAuthority::onServerStopping);

        bus.addListener(EventPriority.HIGH, StarblessedAnkhHandler::onEffectApplicable);
        bus.addListener(EventPriority.HIGH, StarblessedAnkhHandler::onKnockBack);
        bus.addListener(StarblessedAnkhHandler::onDamageTaken);
        bus.addListener(StarblessedAnkhHandler::onPlayerTick);
        bus.addListener(StarblessedAnkhHandler::onPlayerLogout);
        bus.addListener(StarblessedAnkhHandler::onServerStopping);

        bus.addListener(SoundsAA::onPlayerLogout);
        bus.addListener(SoundsAA::onServerStopping);
        bus.addListener((ServerStoppingEvent event) -> Sovereign.clearServer());
    }
}
