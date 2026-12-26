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
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Astral-Sorcery-native crosshair hover overlay for dropped {@link DimmedStarItemEntity} trials:
 * <ul>
 *   <li>Stage 1 (微光): renders all 14 Lumens in two side-by-side native {@link StoredLumenDisplayTooltip}
 *       columns (exact visual match with Astral Sorcery's Radiance Altar hover overlay).</li>
 *   <li>Stage 2 (清辉): renders the 5 Bright Constellations' actual star-charts — dim grayscale
 *       ({@code #676767}) when unlit, luminous constellation color when bathed in an active Focus
 *       Crystal beam — plus a matching Astral lumen-bar convergence gauge when 5/5 align.</li>
 * </ul>
 */
public final class DimmedStarHud {
    private static final double LOOK_RANGE = 6.0;
    private static final double HIT_RADIUS = 0.48;
    private static final UUID LEFT_COL_ID = UUID.fromString("4a574a11-0001-4d1a-8e33-000000000001");
    private static final UUID RIGHT_COL_ID = UUID.fromString("4a574a11-0002-4d1a-8e33-000000000002");

    private static final int CHART_ROW_HEIGHT = 18;
    private static final float CHART_SIZE = 14.0F;
    private static final int UNLIT_GRAY = 0x676767;

    private DimmedStarHud() {}

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null) return;

        DimmedStarItemEntity target = findLookedAtStar(mc, deltaTracker.getGameTimeDeltaPartialTick(true));
        if (target == null) return;

        ItemStack stack = target.getItem();
        if (stack.isEmpty()) return;
        int stage = GuidingStarItem.getStage(stack);

        if (stage == GuidingStarItem.STAGE_GLIMMER) {
            renderLumenOverlay(graphics, mc.font, stack);
        } else if (stage == GuidingStarItem.STAGE_LUSTRE) {
            renderConstellationOverlay(graphics, mc.font, target);
        }
    }

    @Nullable
    private static DimmedStarItemEntity findLookedAtStar(Minecraft mc, float partialTick) {
        Level level = mc.level;
        if (level == null || mc.player == null) return null;

        Vec3 eye = mc.player.getEyePosition(partialTick);
        Vec3 look = mc.player.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(LOOK_RANGE));

        AABB searchBox = mc.player.getBoundingBox().expandTowards(look.scale(LOOK_RANGE)).inflate(1.5);
        List<DimmedStarItemEntity> stars = level.getEntitiesOfClass(DimmedStarItemEntity.class, searchBox,
                e -> e.isAlive() && !e.getItem().isEmpty() && !GuidingStarItem.isAwakened(e.getItem()));
        if (stars.isEmpty()) return null;

        // 1. Direct soft-sphere crosshair raycast against hovering Dimmed Star entities
        DimmedStarItemEntity best = null;
        double bestDistSq = LOOK_RANGE * LOOK_RANGE;
        for (DimmedStarItemEntity star : stars) {
            Vec3 center = star.getPosition(partialTick).add(0.0, 0.28, 0.0);
            AABB hitBox = new AABB(
                    center.x - HIT_RADIUS, center.y - HIT_RADIUS, center.z - HIT_RADIUS,
                    center.x + HIT_RADIUS, center.y + HIT_RADIUS, center.z + HIT_RADIUS);
            var clipped = hitBox.clip(eye, end);
            if (clipped.isPresent()) {
                double dSq = eye.distanceToSqr(clipped.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = star;
                }
            }
        }
        if (best != null) return best;

        // 2. Fallback: also show overlay when aiming at the pedestal block directly beneath a hovering Dimmed Star
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = blockHit.getBlockPos();
            for (DimmedStarItemEntity star : stars) {
                if (star.blockPosition().equals(bp) || star.blockPosition().below().equals(bp)
                        || BlockPos.containing(star.getX(), star.getY() - 0.55, star.getZ()).equals(bp)) {
                    return star;
                }
            }
        }
        return null;
    }

    /** Renders all 14 Lumens in two clean side-by-side native Astral Sorcery StoredLumenDisplayTooltip columns. */
    private static void renderLumenOverlay(GuiGraphics graphics, Font font, ItemStack stack) {
        Map<ResourceLocation, Integer> absorbed = GuidingStarItem.getAbsorbedLumens(stack);
        List<LumenAS.DeferredLumen<?>> all = GuidingStarItem.REQUIRED_LUMENS;
        int split = (all.size() + 1) / 2; // 7 left + 7 right

        StoredLumenDisplayTooltip leftTip = buildLumenColumn(LEFT_COL_ID, all.subList(0, split), absorbed);
        StoredLumenDisplayTooltip rightTip = buildLumenColumn(RIGHT_COL_ID, all.subList(split, all.size()), absorbed);

        List<ClientTooltipComponent> leftComps = ClientHooks.gatherTooltipComponentsFromElements(
                ItemStack.EMPTY, List.of(Either.right(leftTip)), 0, graphics.guiWidth(), graphics.guiHeight(), font);
        List<ClientTooltipComponent> rightComps = ClientHooks.gatherTooltipComponentsFromElements(
                ItemStack.EMPTY, List.of(Either.right(rightTip)), 0, graphics.guiWidth(), graphics.guiHeight(), font);

        int colHeight = totalHeight(leftComps);
        int leftW = maxWidth(leftComps, font);
        int baseX = graphics.guiWidth() / 2 + 10;
        int baseY = Math.max(8, (graphics.guiHeight() - colHeight) / 2);

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 400.0F);
        renderTooltipColumn(graphics, font, leftComps, baseX, baseY);
        renderTooltipColumn(graphics, font, rightComps, baseX + leftW + 10, baseY);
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
                                            List<ClientTooltipComponent> comps, int x, int startY) {
        int y = startY;
        for (int i = 0; i < comps.size(); i++) {
            ClientTooltipComponent c = comps.get(i);
            c.renderText(font, x, y, graphics.pose().last().pose(), graphics.bufferSource());
            y += c.getHeight() + (i == 0 ? 2 : 0);
        }
        y = startY;
        for (int i = 0; i < comps.size(); i++) {
            ClientTooltipComponent c = comps.get(i);
            c.renderImage(font, x, y, graphics);
            y += c.getHeight() + (i == 0 ? 2 : 0);
        }
    }

    private static int totalHeight(List<ClientTooltipComponent> comps) {
        int h = 0;
        for (int i = 0; i < comps.size(); i++) {
            h += comps.get(i).getHeight() + (i == 0 ? 2 : 0);
        }
        return h;
    }

    private static int maxWidth(List<ClientTooltipComponent> comps, Font font) {
        int w = 0;
        for (ClientTooltipComponent c : comps) {
            w = Math.max(w, c.getWidth(font));
        }
        return w;
    }

    /**
     * Renders the 5 Bright Constellations' miniature star-charts in Astral Sorcery's hover aesthetic:
     * grayscale (#676767) when unlit, luminous signature constellation color when illuminated.
     */
    private static void renderConstellationOverlay(GuiGraphics graphics, Font font, DimmedStarItemEntity target) {
        int count = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();
        boolean awakening = target.getCeremonyKind() == DimmedStarItemEntity.CEREMONY_FIVE_STAR_AWAKEN;
        int convTicks = awakening ? Math.min(target.getCeremonyTick(), DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK) : 0;
        int totalH = count * CHART_ROW_HEIGHT + (convTicks > 0 ? 14 : 0);
        int baseX = graphics.guiWidth() / 2 + 12;
        int baseY = Math.max(12, (graphics.guiHeight() - totalH) / 2);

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

        // Smooth Astral-style convergence gauge using Astral Sorcery's own lumen bar texture during 5/5 awakening
        if (convTicks > 0) {
            float fill = Mth.clamp(convTicks / (float) DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK, 0F, 1F);
            int barX = baseX + 2;
            int barY = baseY + count * CHART_ROW_HEIGHT + 5;
            RenderingDrawUtil.drawTexturedRectColor(graphics.pose(), TexturesAS.SCREEN_LUMEN_BAR_LARGE,
                    ColorWrapper.opaque(0x666666),
                    barX, barY, 64, 5,
                    new UVFrame(0, 0, 1, 0.5F));
            int filledPx = Math.round(64 * fill);
            if (filledPx > 0) {
                RenderingDrawUtil.drawTexturedRectColor(graphics.pose(), TexturesAS.SCREEN_LUMEN_BAR_LARGE,
                        ColorWrapper.opaque(0xF6E4A4),
                        barX, barY, filledPx, 5,
                        new UVFrame(0, 0.5F, filledPx / 64F, 0.5F));
            }
        }

        graphics.pose().popPose();
    }

    private static void drawConstellationChart(GuiGraphics graphics, BaseConstellation star,
                                               float centerX, float centerY, boolean lit,
                                               long clientTick, int index) {
        var points = star.getStars();
        if (points.isEmpty()) return;

        int minX = points.getFirst().x();
        int maxX = minX;
        int minY = points.getFirst().y();
        int maxY = minY;
        for (var point : points) {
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
