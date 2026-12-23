package com.fly.astraladdon.client;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeAfterimages;
import com.fly.astraladdon.client.effect.BladeClientMarks;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.effect.BladeHighlightEffects;
import com.fly.astraladdon.client.effect.BladeStarEffect;
import com.fly.astraladdon.client.effect.BottledStarsWave;
import com.fly.astraladdon.client.effect.DroppedEquipmentEffects;
import com.fly.astraladdon.client.effect.LucernaLight;
import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import com.fly.astraladdon.client.effect.RadianceTargetMotes;
import com.fly.astraladdon.client.effect.RainySeasonEffects;
import com.fly.astraladdon.client.effect.StarShieldEffects;
import com.fly.astraladdon.client.effect.StarShieldOrbit;
import com.fly.astraladdon.client.effect.StarlightArrowTrail;
import com.fly.astraladdon.client.effect.WhereStarsReturnEffects;
import com.fly.astraladdon.client.event.handler.BladeInputHandler;
import com.fly.astraladdon.client.gui.StellarManaHud;
import com.fly.astraladdon.client.gui.StellarShieldHud;
import com.fly.astraladdon.client.lib.CustomModelsAA;
import com.fly.astraladdon.client.render.AstralShellGlint;
import com.fly.astraladdon.client.render.DroppedEquipmentRenderer;
import com.fly.astraladdon.client.render.RadiancePrismHandAnimation;
import com.fly.astraladdon.client.render.RainySeasonItemRenderer;
import com.fly.astraladdon.client.render.StarfieldTooltipText;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.client.render.entity.AstralBladeRenderer;
import com.fly.astraladdon.client.render.entity.BottledStarRenderer;
import com.fly.astraladdon.client.render.entity.RadianceBoltRenderer;
import com.fly.astraladdon.client.render.entity.RainySeasonStarRenderer;
import com.fly.astraladdon.client.render.entity.StarlightArrowRenderer;
import com.fly.astraladdon.client.util.tooltip.BladeAttunementsClientComponent;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.fly.astraladdon.common.item.BottledStarsItem;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.util.tooltip.BladeAttunementsTooltip;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.io.IOException;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class ClientProxy {

    private ClientProxy() {}

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(BladeInputHandler.RECALL);
    }

    @SubscribeEvent
    public static void registerVisualEffects(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            AstralShellHandler.setClientPlayerResolver((level, id) ->
                    Minecraft.getInstance().isSameThread() ? level.getPlayerByUUID(id) : null);
            NeoForge.EVENT_BUS.addListener(ClientProxy::onClientLogout);
            EffectTemplatesAS.ALL_EFFECT_TEMPLATES.add(BladeStarEffect.TREASURE);
            EffectTemplatesAS.ALL_EFFECT_TEMPLATES.add(BladeStarEffect.LUCERNA);
            EffectTemplatesAS.ALL_EFFECT_TEMPLATES.add(BottledStarsWave.TEMPLATE);
            EffectTemplatesAS.ALL_EFFECT_TEMPLATES.add(StarShieldOrbit.TEMPLATE);
            EffectTemplatesAS.ALL_EFFECT_TEMPLATES.add(RadianceTargetMotes.TEMPLATE);
        });
    }

    private static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        LucernaLight.clear();
        RainySeasonEffects.clear();
        RadiancePrismEffects.clear();
        BladeEffects.clear();
        BladeHighlightEffects.clear();
        BladeClientMarks.useLevel(null);
        BladeAfterimages.tick(null);
        StarShieldEffects.clear();
        StarlightArrowTrail.clear();
        StellarManaSky.clear();
        StellarManaHud.clear();
        StellarShieldHud.clear();
        DroppedEquipmentEffects.clear();
        WhereStarsReturnEffects.clear();
    }

    @SubscribeEvent
    public static void registerItemProperties(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ItemsAA.BOTTLED_STARS.get(), BottledStarsItem.STARS_PROPERTY,
                (stack, level, entity, seed) -> {
                    if (BottledStarsItem.isTomeIcon(stack)) {
                        return BottledStarsItem.PREVIEW_STARS / (float) BottledStarsItem.MAX_VISIBLE_STARS;
                    }
                    if (!(entity instanceof Player player)) {
                        // The dropped item renderer supplies the item's entity ID as its model seed.
                        return level != null && level.getEntity(seed) instanceof ItemEntity drop && drop.getItem() == stack
                                ? BottledStarsItem.PREVIEW_STARS / (float) BottledStarsItem.MAX_VISIBLE_STARS : 0F;
                    }
                    if (!StellarMana.isUnlocked(player)) return 0F;
                    var mana = player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
                    if (mana == null) return 0F;
                    int count = Math.min(BottledStarsItem.MAX_VISIBLE_STARS, Mth.floor(mana.stars()));
                    return count / (float) BottledStarsItem.MAX_VISIBLE_STARS;
                }));
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntitiesAA.ASTRAL_BLADE.get(), AstralBladeRenderer::new);
        event.registerEntityRenderer(EntitiesAA.BOTTLED_STAR.get(), BottledStarRenderer::new);
        event.registerEntityRenderer(EntitiesAA.RADIANCE_BOLT.get(), RadianceBoltRenderer::new);
        event.registerEntityRenderer(EntitiesAA.RAINY_SEASON_STAR.get(), RainySeasonStarRenderer::new);
        event.registerEntityRenderer(EntitiesAA.STARLIGHT_ARROW.get(), StarlightArrowRenderer::new);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, AstralAddon.key("stellar_mana"), StellarManaHud::render);
    }

    @SubscribeEvent
    public static void registerCustomModels(ModelEvent.RegisterAdditional event) {
        CustomModelsAA.registerCustomModels(event);
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(RadiancePrismHandAnimation.INSTANCE, ItemsAA.RADIANCE_PRISM.get());
        event.registerItem(RainySeasonItemRenderer.EXTENSIONS, ItemsAA.RAINY_SEASON.get());
    }

    @SubscribeEvent
    public static void registerTooltipComponents(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(BladeAttunementsTooltip.class, BladeAttunementsClientComponent::new);
    }

    @SubscribeEvent
    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        AstralShellGlint.registerRenderBuffers(event);
        DroppedEquipmentRenderer.registerBuffers(event);
        WhereStarsReturnEffects.registerBuffers(event);
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        StarfieldTooltipText.registerShader(event);
    }
}
