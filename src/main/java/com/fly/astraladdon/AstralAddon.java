package com.fly.astraladdon;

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
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.lib.DataMapsAA;
import com.fly.astraladdon.common.network.BladeRecallPacket;
import com.fly.astraladdon.common.network.DimmedStarEffectPacket;
import com.fly.astraladdon.common.network.GuidingStarActionPacket;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import com.fly.astraladdon.common.network.GuidingStarSyncPacket;
import com.fly.astraladdon.common.network.LibraCastPacket;
import com.fly.astraladdon.common.network.RadiancePrismShot;
import com.fly.astraladdon.common.network.NightHunterAimPacket;
import com.fly.astraladdon.common.network.RainySeasonLockPacket;
import com.fly.astraladdon.common.network.RainySeasonRainPacket;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.registry.RegistryBootstrap;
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
import com.fly.astraladdon.common.visual.StarShieldImpact;
import com.fly.astraladdon.common.visual.StarblessedAnkhEffect;
import com.fly.astraladdon.common.visual.StarlightArrowEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(AstralAddon.MODID)
public final class AstralAddon {

    public static final String MODID = "astraladdon";

    public AstralAddon(IEventBus modBus) {
        RegistryBootstrap.register(modBus);
        modBus.addListener(this::setup);
        modBus.addListener(BladeRecallPacket::register);
        modBus.addListener(RadiancePrismShot::register);
        modBus.addListener(RainySeasonLockPacket::register);
        modBus.addListener(RainySeasonRainPacket::register);
        modBus.addListener(NightHunterAimPacket::register);
        modBus.addListener(LibraCastPacket::register);
        modBus.addListener(GuidingStarSyncPacket::register);
        modBus.addListener(GuidingStarActionPacket::register);
        modBus.addListener(GuidingStarFeedbackPacket::register);
        modBus.addListener(DimmedStarEffectPacket::register);
        modBus.addListener(DataMapsAA::register);
        NeoForge.EVENT_BUS.addListener(CommandsAA::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(CreativeEquipmentRules::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(AstralBladeHandler::onAltarStart);
        NeoForge.EVENT_BUS.addListener(AstralBladeHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AstralBladeHandler::onBladeToss);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BladeAttunementPerks::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::pierceArmor);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::showArmorPierce);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::recordOwnerAssist);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::tickCombatEffects);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(AstralBladeCombat::onServerStopping);
        NeoForge.EVENT_BUS.addListener(AstralBladeTreasure::clearLegacyGlow);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AstralBladeCombat::dropTreasure);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DeathConstellationHandler::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(WhereStarsReturnHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(WhereStarsReturnHandler::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(WhereStarsReturnHandler::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(WhereStarsReturnHandler::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(WhereStarsReturnHandler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(StellarManaHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(StarShieldHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(AstralShellHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(AstralShellHandler::onEquipmentChange);
        NeoForge.EVENT_BUS.addListener(AstralVeilHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, StellarManaHandler::onDamageTaken);
        NeoForge.EVENT_BUS.addListener(StellarManaHandler::onDamageDealt);
        NeoForge.EVENT_BUS.addListener(BottledStarsHandler::onLevelTick);
        NeoForge.EVENT_BUS.addListener(BottledStarsHandler::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(BottledStarsHandler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onLevelTick);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(RainySeasonCombat::onServerStopping);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, NightHunterCrownHandler::onGetProjectile);
        NeoForge.EVENT_BUS.addListener(NightHunterCrownHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AstralVeilHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AstralVeilHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LibraHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(LibraHandler::onDamageDealt);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onLevelTick);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(LibraCombat::onServerStopping);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onLevelTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, GuidingStarRitual::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onPlayerRespawn);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(GuidingStarRitual::onServerStopping);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StarShieldHandler::onDamage);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, StarblessedAnkhHandler::onEffectApplicable);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, StarblessedAnkhHandler::onKnockBack);
        NeoForge.EVENT_BUS.addListener(StarblessedAnkhHandler::onDamageTaken);
        NeoForge.EVENT_BUS.addListener(StarblessedAnkhHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(StarblessedAnkhHandler::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(StarblessedAnkhHandler::onServerStopping);
    }

    private void setup(FMLCommonSetupEvent event) {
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
        });
    }

    public static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
