package com.fly.astraladdon.client.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class BladeInputHandler {
    private static boolean attackHeld;
    private static boolean useHeld;

    private BladeInputHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() && !event.isUseItem()) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.gameMode == null || player.isSpectator()) return;

        // A held click repeats on blocks. Suppress the rest of that press even after the
        // server empties the hand, so it cannot start mining or activate the targeted block.
        boolean repeat = event.isAttack() ? attackHeld : useHeld;
        InteractionHand hand = player.getMainHandItem().is(ItemsAA.ASTRAL_BLADE)
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!repeat && !player.getItemInHand(hand).is(ItemsAA.ASTRAL_BLADE)) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (repeat) return;

        if (event.isAttack()) attackHeld = true;
        else useHeld = true;
        // Send vanilla use-in-air for either key, before vanilla dispatches to the crosshair target.
        if (client.gameMode.useItem(player, hand).shouldSwing()) player.swing(hand);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.player == null || !client.options.keyAttack.isDown()) attackHeld = false;
        if (client.player == null || !client.options.keyUse.isDown()) useHeld = false;
    }
}
