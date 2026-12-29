package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.libra.LibraDebt;
import com.fly.astraladdon.common.network.LibraCastPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class LibraInputHandler {
    public static final int LEFT_CAST_TICKS = 12;
    public static final int VERDICT_KICK_TICKS = 10;

    private static LocalPlayer previousPlayer;
    private static boolean useHeld;

    private static int hoveredTargetId = -1;
    private static float hoveredDebt;

    private static float prevTilt;
    private static float tilt;
    private static float tiltVelocity;

    private static float prevCharge;
    private static float charge;
    private static float prevChannelSpin;
    private static float channelSpin;
    private static float channelSpinSpeed;

    private static int leftCastAge = LEFT_CAST_TICKS;
    private static int verdictKickAge = VERDICT_KICK_TICKS;
    private static float prevSnapFlash;
    private static float snapFlash;

    private LibraInputHandler() {}

    public static void clear() {
        previousPlayer = null;
        useHeld = false;
        hoveredTargetId = -1;
        hoveredDebt = 0F;
        prevTilt = tilt = tiltVelocity = 0F;
        prevCharge = charge = 0F;
        prevChannelSpin = channelSpin = channelSpinSpeed = 0F;
        leftCastAge = LEFT_CAST_TICKS;
        verdictKickAge = VERDICT_KICK_TICKS;
        prevSnapFlash = snapFlash = 0F;
    }

    public static void onWeighImpulse(float ratio) {
        float kick = Mth.clamp(0.12F + ratio * 0.24F, 0.12F, 0.40F);
        tiltVelocity += kick;
    }

    public static void onLeftCastAnim() {
        // Guard against double-reset when server SINGLE_CAST packet arrives 1-3 ticks after local click
        if (leftCastAge >= 4) {
            leftCastAge = 0;
            tiltVelocity -= Math.max(0.28F, tilt * 0.90F);
        }
        snapFlash = 1.0F;
    }

    public static void onGrandVerdictAnim() {
        verdictKickAge = 0;
        tiltVelocity -= Math.max(0.24F, tilt * 0.85F);
        snapFlash = 1.0F;
    }

    public static int hoveredTargetId() {
        return hoveredTargetId;
    }

    public static float hoveredDebt() {
        return hoveredDebt;
    }

    public static boolean channeling(LocalPlayer player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(ItemsAA.LIBRA);
    }

    /** Normalized tilt: flat (0) unless pointing at an indebted creature. */
    public static float currentTilt(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevTilt, tilt), -0.15F, 1.35F);
    }

    public static float chargeProgress(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevCharge, charge), 0F, 1F);
    }

    public static float channelSpin(float partialTick) {
        return Mth.lerp(partialTick, prevChannelSpin, channelSpin);
    }

    public static float leftCastAge(float partialTick) {
        return leftCastAge >= LEFT_CAST_TICKS ? LEFT_CAST_TICKS : leftCastAge + partialTick;
    }

    public static float verdictKickAge(float partialTick) {
        return verdictKickAge >= VERDICT_KICK_TICKS ? VERDICT_KICK_TICKS : verdictKickAge + partialTick;
    }

    public static float snapFlash(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevSnapFlash, snapFlash), 0F, 1F);
    }

    /** Crisp 0..1 flash curve for the twin stars inside both pans on left-click. */
    public static float leftStarFlash(float partialTick) {
        float age = leftCastAge(partialTick);
        if (age >= LEFT_CAST_TICKS) return 0F;
        if (age < 1.6F) {
            return Mth.clamp(age / 1.6F, 0F, 1F);
        }
        float t = (age - 1.6F) / (LEFT_CAST_TICKS - 1.6F);
        return (1F - t) * (1F - t);
    }

    /** Crisp 0..1 flash curve on right-click Grand Verdict release. */
    public static float verdictFlash(float partialTick) {
        float age = verdictKickAge(partialTick);
        if (age >= VERDICT_KICK_TICKS) return 0F;
        float t = age / VERDICT_KICK_TICKS;
        return (1F - t) * (1F - t);
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (event.isCanceled() || player == null || client.gameMode == null || player.isSpectator()
                || !player.getMainHandItem().is(ItemsAA.LIBRA)) return;

        if (event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!LibraCombat.canUse(player)) return;
            LivingEntity target = LibraCombat.findCursorTarget(player, true);
            if (target == null) return;
            LibraDebt state = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);
            boolean hasDebt = state != null && state.entityDebt(target.getUUID()) > 1.0E-5;
            if (hasDebt && StellarManaHandler.availableGlimmer(player) + 1.0E-6 < LibraCombat.singleGlimmerCost()) {
                ClientSoundsAA.playInsufficient();
                return;
            }
            if (hasDebt) {
                onLeftCastAnim();
            }
            PacketDistributor.sendToServer(new LibraCastPacket(target.getId()));
        } else if (event.isUseItem()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (!useHeld) {
                useHeld = true;
                if (LibraCombat.canUse(player) && !StellarManaHandler.hasStars(player, LibraCombat.grandStarCost())) {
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
            clear();
            previousPlayer = player;
        }
        if (!client.options.keyUse.isDown()) {
            useHeld = false;
        }
        if (player == null || client.isPaused() || client.level == null) return;

        boolean holding = (player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA))
                && !player.isSpectator();
        LibraDebt state = player.getExistingDataOrNull(AttachmentsAA.LIBRA_DEBT);

        // 1. Track gazed indebted target
        hoveredTargetId = -1;
        hoveredDebt = 0F;
        if (holding && client.screen == null && LibraCombat.canUse(player) && state != null && !state.isEmpty()) {
            LivingEntity target = LibraCombat.findCursorTarget(player, true);
            if (target != null) {
                double individual = state.entityDebt(target.getUUID());
                double species = target instanceof Player ? 0.0 : state.speciesDebt(target.getType());
                double total = individual > 1.0E-5 ? individual : species;
                if (total > 1.0E-5) {
                    hoveredTargetId = target.getId();
                    hoveredDebt = (float) total;
                }
            }
        }

        // 2. Right-click charge & smooth accelerating spin that settles cleanly back to front-facing (0 deg)
        prevCharge = charge;
        prevChannelSpin = channelSpin;
        boolean charging = channeling(player);
        if (charging) {
            charge = Math.min(1F, charge + 1F / LibraCombat.GRAND_CHARGE_TICKS);
            channelSpinSpeed = Mth.lerp(0.16F, channelSpinSpeed, 11.0F + charge * 21.0F);
            channelSpin += channelSpinSpeed;
        } else {
            charge = Math.max(0F, charge - 0.13F);
            float mod = channelSpin % 360.0F;
            if (mod < 0.05F && channelSpinSpeed < 0.1F) {
                prevChannelSpin = 0F;
                channelSpin = 0F;
                channelSpinSpeed = 0F;
            } else {
                float remain = 360.0F - mod;
                if (remain < 0.25F && channelSpinSpeed < 2.0F) {
                    channelSpin += remain;
                    channelSpinSpeed = 0F;
                } else {
                    channelSpinSpeed = Math.max(channelSpinSpeed * 0.86F, Math.min(remain * 0.22F, 12.0F));
                    float step = Math.min(remain, channelSpinSpeed);
                    channelSpin += step;
                    if (remain - step < 0.05F) {
                        channelSpinSpeed = 0F;
                    }
                }
            }
        }

        // 3. Left-click ritual pulse & verdict recoil timers
        if (leftCastAge < LEFT_CAST_TICKS) leftCastAge++;
        if (verdictKickAge < VERDICT_KICK_TICKS) verdictKickAge++;

        // 4. Spring-damper tilt: level when not pointing at any debtor, tilted proportionally when pointing at one
        prevTilt = tilt;
        float desiredRatio = hoveredTargetId >= 0 ? hoveredDebt : 0F;
        float targetTilt = charging
                ? Mth.lerp(charge, Math.min(1.15F, desiredRatio), 0F)
                : Mth.clamp(desiredRatio, 0F, 1.25F);
        float force = (targetTilt - tilt) * 0.24F;
        tiltVelocity = (tiltVelocity + force) * 0.72F;
        tilt = Mth.clamp(tilt + tiltVelocity, -0.18F, 1.35F);

        prevSnapFlash = snapFlash;
        snapFlash = Math.max(0F, snapFlash - 0.10F);
    }
}
