package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.TargetLockStar;
import com.fly.astraladdon.client.sound.ClientSoundsAA;
import com.fly.astraladdon.common.entity.NightHunterCombat;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.NightHunterAimPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class NightHunterCrownInputHandler {

    private static final int LOCK_TINT = 0xB49AFF;

    private static LocalPlayer previousPlayer;
    private static InteractionHand volleyHand;
    private static InteractionHand aimingHand;
    private static NightHunterCombat.Mode aimingMode;
    private static int targetId = -1;
    private static ClientSoundsAA.TrackingSound volleyLoop;

    public static void clear() {
        previousPlayer = null;
        volleyHand = null;
        aimingHand = null;
        aimingMode = null;
        targetId = -1;
        stopVolleyLoop(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isUsingItem()) return;
        InteractionHand hand = event.getHand();
        if (NightHunterCombat.availableMode(player, player.getItemInHand(hand)) != NightHunterCombat.Mode.VOLLEY) {
            return;
        }
        if (!NightHunterCombat.hasGlimmer(player, NightHunterCombat.Mode.VOLLEY)) {
            ClientSoundsAA.playInsufficient();
            return;
        }
        // Volley owns the use action so the bow remains in its idle pose rather than drawing.
        event.setCanceled(true);
        event.setSwingHand(false);
        volleyHand = hand;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (previousPlayer != player) {
            previousPlayer = player;
            aimingMode = null;
            aimingHand = null;
            volleyHand = null;
            targetId = -1;
            stopVolleyLoop(true);
        }
        if (player == null || client.isPaused() || client.level == null) return;
        if (client.screen != null || !client.options.keyUse.isDown()
                || (volleyHand != null && NightHunterCombat.availableMode(player, player.getItemInHand(volleyHand))
                != NightHunterCombat.Mode.VOLLEY)) {
            volleyHand = null;
        }

        if (volleyHand != null && !player.isUsingItem()
                && NightHunterCombat.hasGlimmer(player, NightHunterCombat.Mode.VOLLEY)) {
            aim(player, volleyHand, NightHunterCombat.Mode.VOLLEY);
        } else if (client.screen == null && player.isUsingItem()
                && NightHunterCombat.availableMode(player, player.getUseItem()) == NightHunterCombat.Mode.FOCUS
                && NightHunterCombat.hasGlimmer(player, NightHunterCombat.Mode.FOCUS)) {
            aim(player, player.getUsedItemHand(), NightHunterCombat.Mode.FOCUS);
        } else {
            clearAim();
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || aimingMode == null) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null
                || !(client.level.getEntity(targetId) instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean focus = aimingMode == NightHunterCombat.Mode.FOCUS;
        float draw = focus ? Mth.clamp((player.getTicksUsingItem() + partial)
                / NightHunterCombat.drawTicks(player.getUseItem()), 0F, 1F) : 0F;
        float pulse = focus ? draw : (float) Math.pow(
                0.5F + 0.5F * Mth.cos((player.tickCount + partial) * 0.65F), 1.2);
        TargetLockStar.render(client.renderBuffers().bufferSource(), event.getCamera(), target, partial, pulse, LOCK_TINT, 1F);
    }

    private static void aim(LocalPlayer player, InteractionHand hand, NightHunterCombat.Mode mode) {
        if (mode != aimingMode || hand != aimingHand) {
            clearAim();
        }
        LivingEntity target = player.level().getEntity(targetId) instanceof LivingEntity locked
                && NightHunterCombat.validTarget(player, locked, mode, true) ? locked
                : RainySeasonCombat.findCursorTarget(player, mode == NightHunterCombat.Mode.FOCUS);
        if (target == null) {
            clearAim();
            return;
        }
        boolean acquiredNew = target.getId() != targetId;
        if (acquiredNew || player.tickCount % 4 == 0) {
            PacketDistributor.sendToServer(new NightHunterAimPacket(hand, mode, target.getId()));
        }
        if (acquiredNew) {
            ClientSoundsAA.playTargetLock(mode == NightHunterCombat.Mode.VOLLEY ? 1.08F : 1.0F);
        }
        targetId = target.getId();
        aimingMode = mode;
        aimingHand = hand;
        if (mode == NightHunterCombat.Mode.VOLLEY) {
            if (volleyLoop == null || volleyLoop.isStopped()) {
                volleyLoop = ClientSoundsAA.startTracking(
                        SoundsAA.NIGHT_HUNTER_CROWN_VOLLEY_LOOP.get(),
                        () -> {
                            LocalPlayer current = Minecraft.getInstance().player;
                            return current == null ? null : current.getEyePosition();
                        },
                        true, 0.56F, 1.0F, 4, 6,
                        () -> aimingMode == NightHunterCombat.Mode.VOLLEY && targetId >= 0);
            }
        } else {
            stopVolleyLoop(false);
        }
    }

    private static void clearAim() {
        if (aimingMode == NightHunterCombat.Mode.VOLLEY) {
            PacketDistributor.sendToServer(new NightHunterAimPacket(aimingHand, aimingMode, -1));
        }
        stopVolleyLoop(false);
        aimingMode = null;
        targetId = -1;
    }

    private static void stopVolleyLoop(boolean immediate) {
        if (volleyLoop != null) {
            if (immediate) {
                volleyLoop.stopImmediately();
            } else {
                volleyLoop.fadeOut();
            }
            volleyLoop = null;
        }
    }
}
