package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.network.RainySeasonLockPacket;
import com.fly.astraladdon.common.network.RainySeasonRainPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class RainySeasonInputHandler {
    private static LocalPlayer previousPlayer;
    private static boolean leftRainActive;
    private static float previousOpenBlend;
    private static float openBlend;

    private static boolean useHeld;
    private static int lockedTargetId = -1;
    private static int lockTicks;
    private static int cooldownUntilTick;
    private static ClientSoundsAA.TrackingSound lockChargeSound;

    private RainySeasonInputHandler() {}

    public static boolean locking(LocalPlayer player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ItemsAA.RAINY_SEASON);
    }

    public static float localOpenProgress(float partialTick) {
        float raw = Mth.lerp(partialTick, previousOpenBlend, openBlend);
        return 1F - (1F - raw) * (1F - raw);
    }

    public static int lockedTargetId() {
        return lockedTargetId;
    }

    public static float lockAge(float partialTick) {
        return lockedTargetId < 0 ? 0F : lockTicks + partialTick;
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (event.isCanceled() || player == null || client.gameMode == null || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.RAINY_SEASON)) return;
        if (event.isAttack()) {
            // Left-click is dedicated to holding open the umbrella for surrounding Star Rain.
            event.setCanceled(true);
            event.setSwingHand(false);
            if (StellarMana.isUnlocked(player) && !hasGlimmer(player)) {
                ClientSoundsAA.playInsufficient();
            }
        } else if (event.isUseItem()) {
            // Right-click is dedicated to independent Bright Star target lock & downpour.
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!useHeld) {
                useHeld = true;
                if (StellarMana.isUnlocked(player) && !hasBrightStar(player)) {
                    ClientSoundsAA.playInsufficient();
                } else {
                    client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (previousPlayer != player) {
            previousPlayer = player;
            leftRainActive = false;
            previousOpenBlend = openBlend = 0F;
            useHeld = false;
            lockedTargetId = -1;
            lockTicks = 0;
            cooldownUntilTick = 0;
            stopLockChargeSound(true);
        }
        if (!client.options.keyUse.isDown()) useHeld = false;
        if (player == null || client.isPaused() || client.level == null) return;

        // 1. Independent Left-Click Hold: surrounding Star Rain (spends Glimmer).
        boolean wantRain = client.screen == null
                && client.options.keyAttack.isDown()
                && player.isAlive()
                && !player.isSpectator()
                && player.getMainHandItem().is(ItemsAA.RAINY_SEASON)
                && StellarMana.isUnlocked(player)
                && hasGlimmer(player);
        if (wantRain != leftRainActive) {
            leftRainActive = wantRain;
            PacketDistributor.sendToServer(new RainySeasonRainPacket(wantRain));
        }

        previousOpenBlend = openBlend;
        float step = 1F / RainySeasonCombat.OPEN_TICKS;
        if (leftRainActive || locking(player)) {
            openBlend = Math.min(1F, openBlend + step);
        } else {
            openBlend = Math.max(0F, openBlend - step);
        }

        // 2. Independent Right-Click Hold: Bright Star cursor target lock & Downpour Field.
        boolean canLock = locking(player)
                && client.screen == null
                && player.tickCount >= cooldownUntilTick
                && StellarMana.isUnlocked(player)
                && hasBrightStar(player);

        if (!canLock) {
            clearLock(true);
            return;
        }

        LivingEntity currentTarget = lockedTargetId >= 0
                && client.level.getEntity(lockedTargetId) instanceof LivingEntity living
                && RainySeasonCombat.isValidLockedTarget(
                        player, living, RainySeasonCombat.LOCK_KEEP_RANGE, RainySeasonCombat.LOCK_KEEP_ANGLE_RAD)
                ? living : null;

        if (currentTarget == null) {
            LivingEntity acquired = RainySeasonCombat.findCursorTarget(player);
            if (acquired == null) {
                clearLock(true);
                return;
            }
            lockedTargetId = acquired.getId();
            lockTicks = 0;
            ClientSoundsAA.playTargetLock(1.04F);
            startLockChargeSound();
            PacketDistributor.sendToServer(new RainySeasonLockPacket(lockedTargetId));
            return;
        }

        lockTicks++;
        if (lockTicks >= RainySeasonCombat.LOCK_CHARGE_TICKS) {
            cooldownUntilTick = player.tickCount + RainySeasonCombat.LOCK_COOLDOWN_TICKS;
            clearLock(false);
        }
    }

    private static boolean hasGlimmer(LocalPlayer player) {
        var mana = player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        return mana != null && mana.mana() >= RainySeasonCombat.GLIMMER_COST;
    }

    private static boolean hasBrightStar(LocalPlayer player) {
        var mana = player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        return mana != null && mana.stars() >= 1.0;
    }

    private static void startLockChargeSound() {
        stopLockChargeSound(false);
        lockChargeSound = ClientSoundsAA.startTracking(
                SoundsAA.RAINY_SEASON_LOCK_CHARGE.get(),
                () -> {
                    var p = Minecraft.getInstance().player;
                    return p == null ? null : p.getEyePosition();
                },
                false, 0.72F, 1.0F, 2, 4,
                () -> lockedTargetId >= 0);
    }

    private static void stopLockChargeSound(boolean immediate) {
        if (lockChargeSound != null) {
            if (immediate) lockChargeSound.stopImmediately();
            else lockChargeSound.fadeOut();
            lockChargeSound = null;
        }
    }

    private static void clearLock(boolean notifyServer) {
        if (lockedTargetId != -1) {
            lockedTargetId = -1;
            lockTicks = 0;
            stopLockChargeSound(false);
            if (notifyServer) {
                PacketDistributor.sendToServer(new RainySeasonLockPacket(-1));
            }
        }
    }
}
