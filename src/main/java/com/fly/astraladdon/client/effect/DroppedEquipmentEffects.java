package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.DroppedEquipmentRenderer;
import com.fly.astraladdon.client.render.DroppedEquipmentRenderer.Style;
import com.fly.astraladdon.client.render.DroppedEquipmentRenderer.TrailPoint;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class DroppedEquipmentEffects {

    private static final Map<ItemEntity, Drop> DROPS = new IdentityHashMap<>();
    private static ClientLevel level;

    @SubscribeEvent
    public static void onItemTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || !(item.level() instanceof ClientLevel current)) {
            return;
        }
        useLevel(current);
        if (!item.isAlive() || item.getItem().isEmpty()) {
            DROPS.remove(item);
            return;
        }

        Drop drop = DROPS.get(item);
        Item stackItem = item.getItem().getItem();
        if (drop == null || drop.stackItem != stackItem) {
            Style style = Style.forItem(stackItem);
            if (style == null) {
                DROPS.remove(item);
                return;
            }
            drop = new Drop(stackItem, style);
            DROPS.put(item, drop);
        }
        drop.tick(item);
    }

    @SubscribeEvent
    public static void onItemLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() == level && event.getEntity() instanceof ItemEntity item) {
            DROPS.remove(item);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft client = Minecraft.getInstance();
        useLevel(client.level);
        if (DROPS.isEmpty()) return;

        Camera camera = event.getCamera();
        Vec3 cameraPosition = camera.getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        DroppedEquipmentRenderer renderer = null;
        for (Map.Entry<ItemEntity, Drop> entry : DROPS.entrySet()) {
            ItemEntity item = entry.getKey();
            Drop drop = entry.getValue();
            if (!item.isAlive() || item.getItem().isEmpty() || item.getItem().getItem() != drop.stackItem) {
                continue;
            }
            double distance = item.distanceToSqr(cameraPosition);
            if (distance >= 28.0D * 28.0D || !event.getFrustum().isVisible(item.getBoundingBox().inflate(0.85D))) {
                continue;
            }
            float opacity = (float) Mth.clamp((28.0D * 28.0D - distance) / (28.0D * 28.0D - 17.0D * 17.0D), 0.0D, 1.0D);
            if (renderer == null) {
                renderer = new DroppedEquipmentRenderer(client.getItemRenderer(), camera, buffers, partialTick);
            }
            renderer.render(item, drop.style, drop.trail, drop.airborne, drop.impact, drop.impactTick, opacity);
        }
        if (renderer != null) {
            renderer.finish();
        }
    }

    public static void clear() {
        useLevel(null);
    }

    private static void useLevel(ClientLevel current) {
        if (level != current) {
            DROPS.clear();
            level = current;
        }
    }

    private static class Drop {

        private final Item stackItem;
        private final Style style;
        private final Deque<TrailPoint> trail = new ArrayDeque<>();
        private boolean airborne;
        private Vec3 impact;
        private int impactTick;

        private Drop(Item stackItem, Style style) {
            this.stackItem = stackItem;
            this.style = style;
        }

        private void tick(ItemEntity item) {
            int now = item.tickCount;
            while (!this.trail.isEmpty() && now - this.trail.getFirst().tick() >= DroppedEquipmentRenderer.TRAIL_TICKS) {
                this.trail.removeFirst();
            }
            Vec3 previous = new Vec3(item.xOld, item.yOld, item.zOld);
            Vec3 current = item.position();
            double motion = previous.distanceToSqr(current);
            if (motion > 4.0D) {
                this.trail.clear();
                this.airborne = false;
                this.impact = null;
            }

            if (item.onGround()) {
                if (this.airborne) {
                    this.impact = current;
                    this.impactTick = now;
                    this.trail.addLast(new TrailPoint(current, now));
                }
                this.airborne = false;
            } else if (motion > 0.0025D && motion <= 4.0D) {
                if (!this.airborne) {
                    this.trail.clear();
                    this.trail.addLast(new TrailPoint(previous, now - 1));
                }
                this.trail.addLast(new TrailPoint(current, now));
                this.airborne = true;
            }
            if (this.impact != null && now - this.impactTick >= DroppedEquipmentRenderer.IMPACT_TICKS) {
                this.impact = null;
            }
        }
    }
}
