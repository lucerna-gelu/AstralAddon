package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Either;
import hellfirepvp.astralsorcery.client.ClientProxy;
import hellfirepvp.astralsorcery.client.lib.TexturesAS;
import hellfirepvp.astralsorcery.client.resource.UVFrame;
import hellfirepvp.astralsorcery.client.util.RenderConstellationUtil;
import hellfirepvp.astralsorcery.client.util.RenderingDrawUtil;
import hellfirepvp.astralsorcery.common.component.StoredLumenComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.tooltip.StoredLumenDisplayTooltip;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class DimmedStarHud {

    private static final double LOOK_RANGE = 6.0;
    private static final double HIT_RADIUS = 0.48;
    private static final UUID LEFT_COL_ID = UUID.fromString("4a574a11-0001-4d1a-8e33-000000000001");
    private static final UUID RIGHT_COL_ID = UUID.fromString("4a574a11-0002-4d1a-8e33-000000000002");

    private static final int CHART_ROW_HEIGHT = 18;
    private static final float CHART_SIZE = 14.0F;
    private static final int UNLIT_GRAY = 0x676767;

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || client.level == null || client.player == null) return;

        DimmedStarItemEntity target = findLookedAtStar(client, deltaTracker.getGameTimeDeltaPartialTick(true));
        if (target == null) return;

        ItemStack stack = target.getItem();
        if (stack.isEmpty()) return;
        int stage = GuidingStarItem.getStage(stack);

        if (stage == GuidingStarItem.STAGE_GLIMMER) {
            renderLumenOverlay(graphics, client.font, stack);
        } else if (stage == GuidingStarItem.STAGE_LUSTRE) {
            renderConstellationOverlay(graphics, client.font, target);
        }
    }

    @Nullable
    private static DimmedStarItemEntity findLookedAtStar(Minecraft client, float partialTick) {
        Level level = client.level;
        if (level == null || client.player == null) return null;

        Vec3 eye = client.player.getEyePosition(partialTick);
        Vec3 look = client.player.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(LOOK_RANGE));

        AABB searchBox = client.player.getBoundingBox().expandTowards(look.scale(LOOK_RANGE)).inflate(1.5);
        List<DimmedStarItemEntity> stars = level.getEntitiesOfClass(DimmedStarItemEntity.class, searchBox,
                entity -> entity.isAlive() && !entity.getItem().isEmpty() && !GuidingStarItem.isAwakened(entity.getItem()));
        if (stars.isEmpty()) return null;

        DimmedStarItemEntity best = null;
        double bestDistSq = LOOK_RANGE * LOOK_RANGE;
        for (DimmedStarItemEntity star : stars) {
            Vec3 center = star.getPosition(partialTick).add(0.0, 0.28, 0.0);
            AABB hitBox = new AABB(
                    center.x - HIT_RADIUS, center.y - HIT_RADIUS, center.z - HIT_RADIUS,
                    center.x + HIT_RADIUS, center.y + HIT_RADIUS, center.z + HIT_RADIUS);
            Optional<Vec3> clipped = hitBox.clip(eye, end);
            if (clipped.isPresent()) {
                double distSq = eye.distanceToSqr(clipped.get());
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    best = star;
                }
            }
        }
        if (best != null) return best;

        // Also show the overlay when aiming at the block directly beneath a hovering star.
        HitResult hit = client.hitResult;
        if (hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
            BlockPos blockPos = blockHit.getBlockPos();
            for (DimmedStarItemEntity star : stars) {
                if (star.blockPosition().equals(blockPos) || star.blockPosition().below().equals(blockPos)
                        || BlockPos.containing(star.getX(), star.getY() - 0.55, star.getZ()).equals(blockPos)) {
                    return star;
                }
            }
        }
        return null;
    }

    private static void renderLumenOverlay(GuiGraphics graphics, Font font, ItemStack stack) {
        Map<ResourceLocation, Integer> absorbed = GuidingStarItem.getAbsorbedLumens(stack);
        List<LumenAS.DeferredLumen<?>> all = GuidingStarItem.REQUIRED_LUMENS;
        int split = (all.size() + 1) / 2;

        StoredLumenDisplayTooltip leftTip = buildLumenColumn(LEFT_COL_ID, all.subList(0, split), absorbed);
        StoredLumenDisplayTooltip rightTip = buildLumenColumn(RIGHT_COL_ID, all.subList(split, all.size()), absorbed);

        List<ClientTooltipComponent> leftComponents = ClientHooks.gatherTooltipComponentsFromElements(
                ItemStack.EMPTY, List.of(Either.right(leftTip)), 0, graphics.guiWidth(), graphics.guiHeight(), font);
        List<ClientTooltipComponent> rightComponents = ClientHooks.gatherTooltipComponentsFromElements(
                ItemStack.EMPTY, List.of(Either.right(rightTip)), 0, graphics.guiWidth(), graphics.guiHeight(), font);

        int colHeight = totalHeight(leftComponents);
        int leftWidth = maxWidth(leftComponents, font);
        int baseX = graphics.guiWidth() / 2 + 10;
        int baseY = Math.max(8, (graphics.guiHeight() - colHeight) / 2);

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        renderTooltipColumn(graphics, font, leftComponents, baseX, baseY);
        renderTooltipColumn(graphics, font, rightComponents, baseX + leftWidth + 10, baseY);
        graphics.pose().popPose();
    }

    private static StoredLumenDisplayTooltip buildLumenColumn(UUID columnId,
                                                              List<LumenAS.DeferredLumen<?>> holders,
                                                              Map<ResourceLocation, Integer> absorbed) {
        List<StoredLumenComponent.StoredLumen> entries = new ArrayList<>(holders.size());
        List<StoredLumenComponent.StoredLumenDisplay> displays = new ArrayList<>(holders.size());
        for (LumenAS.DeferredLumen<?> holder : holders) {
            Lumen lumen = holder.get();
            int amount = Math.min(DimmedStarItemEntity.LUMEN_COST_PER_TYPE,
                    Math.max(0, absorbed.getOrDefault(holder.getId(), 0)));
            entries.add(new StoredLumenComponent.StoredLumen(lumen, amount, DimmedStarItemEntity.LUMEN_COST_PER_TYPE));
            lumen.getRegistryKey().ifPresent(key -> displays.add(
                    new StoredLumenComponent.StoredLumenDisplay(key, true, lumen.getName())));
        }
        return StoredLumenDisplayTooltip.of(columnId, new StoredLumenComponent(entries, displays));
    }

    private static void renderTooltipColumn(GuiGraphics graphics, Font font,
                                            List<ClientTooltipComponent> components, int x, int startY) {
        int y = startY;
        for (int i = 0; i < components.size(); i++) {
            ClientTooltipComponent component = components.get(i);
            component.renderText(font, x, y, graphics.pose().last().pose(), graphics.bufferSource());
            y += component.getHeight() + (i == 0 ? 2 : 0);
        }
        y = startY;
        for (int i = 0; i < components.size(); i++) {
            ClientTooltipComponent component = components.get(i);
            component.renderImage(font, x, y, graphics);
            y += component.getHeight() + (i == 0 ? 2 : 0);
        }
    }

    private static int totalHeight(List<ClientTooltipComponent> components) {
        int height = 0;
        for (int i = 0; i < components.size(); i++) {
            height += components.get(i).getHeight() + (i == 0 ? 2 : 0);
        }
        return height;
    }

    private static int maxWidth(List<ClientTooltipComponent> components, Font font) {
        int width = 0;
        for (ClientTooltipComponent component : components) {
            width = Math.max(width, component.getWidth(font));
        }
        return width;
    }

    private static void renderConstellationOverlay(GuiGraphics graphics, Font font, DimmedStarItemEntity target) {
        int count = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();
        boolean awakening = target.getCeremonyKind() == DimmedStarItemEntity.CEREMONY_FIVE_STAR_AWAKEN;
        int convergenceTicks = awakening ? Math.min(target.getCeremonyTick(), DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK) : 0;
        int totalHeight = count * CHART_ROW_HEIGHT + (convergenceTicks > 0 ? 14 : 0);
        int baseX = graphics.guiWidth() / 2 + 12;
        int baseY = Math.max(12, (graphics.guiHeight() - totalHeight) / 2);

        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            long clientTick = ClientProxy.getClientTick();
            for (int i = 0; i < count; i++) {
                BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
                boolean lit = awakening || target.isConstellationLit(i);
                float centerX = baseX + CHART_ROW_HEIGHT * 0.5F;
                float centerY = baseY + (i + 0.5F) * CHART_ROW_HEIGHT;
                drawConstellationChart(graphics, cst, centerX, centerY, lit, clientTick, i);
            }
        } finally {
            RenderSystem.disableBlend();
        }

        for (int i = 0; i < count; i++) {
            BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
            boolean lit = awakening || target.isConstellationLit(i);
            Component name = cst.getName();
            int textColor = lit ? (0xFF000000 | (cst.getConstellationColor().brighter().getColor() & 0xFFFFFF))
                    : 0xFF7A7F8A;
            int textY = baseY + i * CHART_ROW_HEIGHT + (CHART_ROW_HEIGHT - font.lineHeight) / 2;
            graphics.drawString(font, name, baseX + CHART_ROW_HEIGHT + 4, textY, textColor, true);
        }

        if (convergenceTicks > 0) {
            float fill = Mth.clamp(convergenceTicks / (float) DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK, 0F, 1F);
            int barX = baseX + 2;
            int barY = baseY + count * CHART_ROW_HEIGHT + 5;
            RenderingDrawUtil.drawTexturedRectColor(graphics.pose(), TexturesAS.SCREEN_LUMEN_BAR_LARGE,
                    ColorWrapper.opaque(0x666666),
                    barX, barY, 64, 5,
                    new UVFrame(0F, 0F, 1F, 0.5F));
            int filledPx = Math.round(64 * fill);
            if (filledPx > 0) {
                RenderingDrawUtil.drawTexturedRectColor(graphics.pose(), TexturesAS.SCREEN_LUMEN_BAR_LARGE,
                        ColorWrapper.opaque(0xF6E4A4),
                        barX, barY, filledPx, 5,
                        new UVFrame(0F, 0.5F, filledPx / 64F, 0.5F));
            }
        }

        graphics.pose().popPose();
    }

    private static void drawConstellationChart(GuiGraphics graphics, BaseConstellation star,
                                               float centerX, float centerY, boolean lit,
                                               long clientTick, int index) {
        List<StarLocation> points = star.getStars();
        if (points.isEmpty()) return;

        int minX = points.getFirst().x();
        int maxX = minX;
        int minY = points.getFirst().y();
        int maxY = minY;
        for (StarLocation point : points) {
            minX = Math.min(minX, point.x());
            maxX = Math.max(maxX, point.x());
            minY = Math.min(minY, point.y());
            maxY = Math.max(maxY, point.y());
        }

        float scale = CHART_SIZE / (Math.max(maxX - minX, maxY - minY) + 2.0F);
        float gridSize = BaseConstellation.STAR_GRID_WIDTH_HEIGHT * scale;
        float x = centerX - (minX + maxX) * 0.5F * scale;
        float y = centerY - (minY + maxY) * 0.5F * scale;

        ColorWrapper color = lit ? star.getConstellationColor().brighter() : ColorWrapper.opaque(UNLIT_GRAY);
        float alpha = lit ? (0.88F + 0.12F * Mth.sin((clientTick + index * 9) * 0.14F)) : 0.62F;
        RenderConstellationUtil.drawConstellationUI(color, star, graphics.pose(),
                x, y, gridSize, gridSize, 0.5F, () -> alpha, lit, false);
    }
}
