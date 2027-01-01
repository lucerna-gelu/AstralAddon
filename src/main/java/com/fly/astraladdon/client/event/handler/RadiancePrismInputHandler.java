package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import com.fly.astraladdon.common.entity.RadiancePrismCombat;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.network.RadiancePrismShot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class RadiancePrismInputHandler {

    public static final float SHOT_ANIM_TICKS = RadiancePrismCombat.SHOT_INTERVAL;

    private static LocalPlayer previousPlayer;
    private static int nextShot;
    private static boolean useHeld;

    private static int lastShotTick = -1000;
    private static int shotCount;
    private static float previousChannelBlend;
    private static float channelBlend;
    private static float previousSpin;
    private static float spin;
    private static float spinVelocity;
    private static int focusLockTick = -1000;
    private static boolean wasFocused;

    public static void clear() {
        previousPlayer = null;
        nextShot = 0;
        useHeld = false;
        lastShotTick = -1000;
        shotCount = 0;
        previousChannelBlend = 0F;
        channelBlend = 0F;
        previousSpin = 0F;
        spin = 0F;
        spinVelocity = 0F;
        focusLockTick = -1000;
        wasFocused = false;
    }

    public static boolean channeling(LocalPlayer player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ItemsAA.RADIANCE_PRISM);
    }

    public static float shotAge(LocalPlayer player, float partialTick) {
        if (player == null || player != previousPlayer) return SHOT_ANIM_TICKS;
        return player.tickCount - lastShotTick + partialTick;
    }

    public static int shotCount() {
        return shotCount;
    }

    public static float channelBlend(LocalPlayer player, float partialTick) {
        if (player == null || player != previousPlayer) return 0F;
        return Mth.lerp(partialTick, previousChannelBlend, channelBlend);
    }

    public static float channelSpin(LocalPlayer player, float partialTick) {
        if (player == null || player != previousPlayer) return 0F;
        return Mth.lerp(partialTick, previousSpin, spin);
    }

    public static float focusLockAge(LocalPlayer player, float partialTick) {
        if (player == null || player != previousPlayer) return 100F;
        return player.tickCount - focusLockTick + partialTick;
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (event.isCanceled() || player == null || client.gameMode == null || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM)) {
            return;
        }
        if (event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            requestShot(player);
        } else if (event.isUseItem()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!useHeld) {
                useHeld = true;
                if (RadiancePrismCombat.canUse(player)
                        && StellarManaHandler.availableGlimmer(player) + 1.0E-6 < RadiancePrismCombat.beamCost()) {
                    ClientSoundsAA.playInsufficient();
                } else {
                    client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (previousPlayer != player) {
            clear();
            previousPlayer = player;
        }
        if (!client.options.keyUse.isDown()) {
            useHeld = false;
        }
        if (player == null || client.isPaused()) return;

        if (channeling(player) && client.gameMode != null && (!client.options.keyUse.isDown() || client.screen != null)) {
            client.gameMode.releaseUsingItem(player);
        }
        if (client.screen == null && client.options.keyAttack.isDown()) {
            requestShot(player);
        }

        previousChannelBlend = channelBlend;
        previousSpin = spin;
        boolean activeChannel = channeling(player);
        if (activeChannel) {
            channelBlend = Math.min(1F, channelBlend + 1F / 7F);
            int useTicks = player.getTicksUsingItem();
            float charge = Mth.clamp(useTicks / (float) RadianceBeamPath.CHARGE_TICKS, 0F, 1F);
            boolean focused = RadiancePrismEffects.isFocused(player);
            if (focused && !wasFocused) {
                focusLockTick = player.tickCount;
            }
            wasFocused = focused;
            float targetSpeed = focused ? 11.5F : Mth.lerp(charge * charge, 2.4F, 14.5F);
            spinVelocity = Mth.lerp(0.22F, spinVelocity, targetSpeed);
        } else {
            channelBlend = Math.max(0F, channelBlend - 1F / 7F);
            wasFocused = false;
            spinVelocity *= 0.78F;
            if (spinVelocity < 0.05F) {
                spinVelocity = 0F;
            }
        }
        spin += spinVelocity;
        if (spin > 36000F) {
            spin -= 36000F;
            previousSpin -= 36000F;
        }
    }

    private static void requestShot(LocalPlayer player) {
        if (player.tickCount < nextShot || !player.isAlive() || player.isSpectator() || player.isUsingItem()
                || !player.getMainHandItem().is(ItemsAA.RADIANCE_PRISM) || !RadiancePrismCombat.canUse(player)) {
            return;
        }
        if (StellarManaHandler.availableGlimmer(player) + 1.0E-6 < RadiancePrismCombat.boltCost()) {
            ClientSoundsAA.playInsufficient();
            return;
        }
        nextShot = player.tickCount + RadiancePrismCombat.SHOT_INTERVAL;
        lastShotTick = player.tickCount;
        shotCount++;
        PacketDistributor.sendToServer(RadiancePrismShot.INSTANCE);
    }
}
