package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.network.BladeRecallPacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class BladeInputHandler {

    public static final KeyMapping RECALL = new KeyMapping(AstralBladeHandler.RECALL_KEY, KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.astraladdon");

    private static final int RECALL_REFRESH_INTERVAL = 10;

    private static boolean attackHeld;
    private static boolean useHeld;
    private static boolean recallHeld;
    private static int nextRecallRefresh;
    private static LocalPlayer recallPlayer;

    public static void clear() {
        attackHeld = false;
        useHeld = false;
        recallHeld = false;
        nextRecallRefresh = 0;
        recallPlayer = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() && !event.isUseItem()) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null || player.isSpectator()) return;

        // A held click repeats on blocks; suppress the rest of that press even after the
        // server empties the hand so it cannot mine or activate the targeted block.
        boolean repeat = event.isAttack() ? attackHeld : useHeld;
        InteractionHand hand = player.getMainHandItem().is(ItemsAA.ASTRAL_BLADE)
                ? InteractionHand.MAIN_HAND
                : InteractionHand.OFF_HAND;
        if (!repeat && !player.getItemInHand(hand).is(ItemsAA.ASTRAL_BLADE)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (repeat) return;

        if (event.isAttack()) {
            attackHeld = true;
        } else {
            useHeld = true;
        }
        // Dispatch vanilla use-in-air for either key before vanilla handles the crosshair target.
        if (client.gameMode.useItem(player, hand).shouldSwing()) {
            player.swing(hand);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            Sovereign.refreshSky(client.level);
        }
        if (client.player == null || !client.options.keyAttack.isDown()) {
            attackHeld = false;
        }
        if (client.player == null || !client.options.keyUse.isDown()) {
            useHeld = false;
        }
        if (client.player != recallPlayer) {
            recallPlayer = client.player;
            recallHeld = false;
            nextRecallRefresh = 0;
        }
        if (recallPlayer == null || client.getConnection() == null) return;
        boolean held = client.screen == null && client.isWindowActive() && recallPlayer.isAlive()
                && !recallPlayer.isSpectator() && !RECALL.isUnbound() && RECALL.isDown();
        if (held != recallHeld || (held && recallPlayer.tickCount >= nextRecallRefresh)) {
            recallHeld = held;
            nextRecallRefresh = recallPlayer.tickCount + RECALL_REFRESH_INTERVAL;
            PacketDistributor.sendToServer(new BladeRecallPacket(held));
        }
    }
}
