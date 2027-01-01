package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.CustomModelsAA;
import com.fly.astraladdon.client.render.entity.AstralBladeRenderer;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class BladeAfterimages {

    private static final int LIFETIME = 8;
    private static final double SPACING = 1.65;
    private static final int MAX_SNAPSHOTS = 96;
    private static final int DARK_AFTERIMAGE_RGB = 0x8F5BFF;
    private static final Deque<Snapshot> SNAPSHOTS = new ArrayDeque<>();
    private static final Map<AstralBladeEntity, Double> TO_NEXT = new HashMap<>();

    private static ClientLevel level;

    public static void tick(ClientLevel current) {
        if (level != current) {
            level = current;
            SNAPSHOTS.clear();
            TO_NEXT.clear();
        }
        if (level != null) {
            TO_NEXT.keySet().removeIf(blade -> blade.isRemoved() || !blade.isStriking() || blade.isVoidHidden());
            while (!SNAPSHOTS.isEmpty() && level.getGameTime() - SNAPSHOTS.getFirst().born() >= LIFETIME) {
                SNAPSHOTS.removeFirst();
            }
        }
    }

    public static void sample(AstralBladeEntity blade, Vec3 from, Vec3 to, double distance) {
        if (level != blade.level()) {
            tick((ClientLevel) blade.level());
        }
        double remaining = TO_NEXT.computeIfAbsent(blade, key -> {
            capture(blade, from);
            return SPACING;
        });
        while (distance >= remaining) {
            capture(blade, from.lerp(to, remaining / distance));
            remaining += SPACING;
        }
        TO_NEXT.put(blade, remaining - distance);
    }

    public static void render(MultiBufferSource.BufferSource buffers, RenderLevelStageEvent event,
                              ClientLevel activeLevel, float partialTick, long gameTime) {
        if (SNAPSHOTS.isEmpty() || activeLevel != level) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        VertexConsumer vertices = buffers.getBuffer(AstralBladeRenderer.GLOW);
        BakedModel glowModel = client.getModelManager().getModel(CustomModelsAA.ASTRAL_BLADE_GLOW);
        int lightRgb = BladeEffects.rgb(BladeAttunement.VICIO);
        float lightR = FastColor.ARGB32.red(lightRgb) / 255.0F;
        float lightG = FastColor.ARGB32.green(lightRgb) / 255.0F;
        float lightB = FastColor.ARGB32.blue(lightRgb) / 255.0F;
        float darkR = FastColor.ARGB32.red(DARK_AFTERIMAGE_RGB) / 255.0F;
        float darkG = FastColor.ARGB32.green(DARK_AFTERIMAGE_RGB) / 255.0F;
        float darkB = FastColor.ARGB32.blue(DARK_AFTERIMAGE_RGB) / 255.0F;
        for (Snapshot snapshot : SNAPSHOTS) {
            float age = gameTime - snapshot.born() + partialTick;
            float alpha = 0.46F * (1.0F - age / LIFETIME);
            if (alpha > 0F) {
                Vec3 relative = snapshot.position().subtract(camera);
                poses.pushPose();
                poses.translate(relative.x, relative.y, relative.z);
                float r = snapshot.darkTwin() ? darkR : lightR;
                float g = snapshot.darkTwin() ? darkG : lightG;
                float b = snapshot.darkTwin() ? darkB : lightB;
                AstralBladeRenderer.drawAfterimage(poses, vertices, glowModel, r, g, b,
                        snapshot.look(), snapshot.bladeAge(), alpha);
                poses.popPose();
            }
        }
        buffers.endBatch(AstralBladeRenderer.GLOW);
    }

    private static void capture(AstralBladeEntity blade, Vec3 position) {
        if (SNAPSHOTS.size() == MAX_SNAPSHOTS) {
            SNAPSHOTS.removeFirst();
        }
        SNAPSHOTS.addLast(new Snapshot(position, blade.getLookAngle(), blade.tickCount, level.getGameTime(), blade.isDarkTwin()));
    }

    private record Snapshot(Vec3 position, Vec3 look, int bladeAge, long born, boolean darkTwin) {}
}
