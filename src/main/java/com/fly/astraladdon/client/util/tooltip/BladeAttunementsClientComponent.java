package com.fly.astraladdon.client.util.tooltip;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.util.tooltip.BladeAttunementsTooltip;
import com.mojang.blaze3d.systems.RenderSystem;
import hellfirepvp.astralsorcery.client.util.RenderConstellationUtil;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

public class BladeAttunementsClientComponent implements ClientTooltipComponent {

    private static final int ROW_HEIGHT = 13;
    private static final int LINE_GAP = 10;
    private static final int TEXT_OFFSET = 17;
    private static final float CHART_SIZE = 11.0F;

    private final List<Row> rows;

    public BladeAttunementsClientComponent(BladeAttunementsTooltip tooltip) {
        this.rows = Stream.concat(
                tooltip.slots().stream().map(BladeSocket::star),
                Arrays.stream(BladeAttunement.values()).filter(star -> tooltip.stats().count(star) > 0))
                .distinct()
                .map(star -> {
                    List<BladeSocket> slots = tooltip.slots().stream().filter(slot -> slot.star() == star).toList();
                    long filled = slots.stream().filter(BladeSocket::filled).count();
                    int active = tooltip.stats().count(star);
                    MutableComponent description;
                    if (filled == 0 && active == 0) {
                        description = Component.translatable("item.astraladdon.astral_blade.unfilled");
                    } else if (active == 0) {
                        description = Component.translatable("item.astraladdon.astral_blade.inactive");
                    } else {
                        description = Component.translatable(
                                "item.astraladdon.astral_blade.effect." + star.id().getPath(),
                                values(star, tooltip.stats()));
                    }
                    if (active > 0 && active < filled) {
                        description = Component.translatable("item.astraladdon.astral_blade.partial", active, description);
                    }
                    return new Row(star, Component.empty().append(star.displayName())
                            .append(" " + filled + "/" + slots.size() + (active > filled ? " +1" : "") + " \u00B7 ")
                            .append(description.withStyle(ChatFormatting.GRAY)));
                })
                .toList();
    }

    @Override
    public int getHeight() {
        // The game places this component ahead of all text below the item name.
        return this.rows.isEmpty() ? 0 : this.rows.size() * ROW_HEIGHT + LINE_GAP;
    }

    @Override
    public int getWidth(Font font) {
        int textWidth = this.rows.stream().mapToInt(row -> font.width(row.text())).max().orElse(0);
        int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.min(TEXT_OFFSET + textWidth, Math.max(TEXT_OFFSET + 1, screenWidth - 24));
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        int textWidth = this.getWidth(font) - TEXT_OFFSET;
        graphics.flush();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int i = 0; i < this.rows.size(); i++) {
                drawConstellation(graphics, this.rows.get(i).attunement().constellation(),
                        x + ROW_HEIGHT * 0.5F, y + (i + 0.5F) * ROW_HEIGHT);
            }
        } finally {
            RenderSystem.disableBlend();
        }
        for (int i = 0; i < this.rows.size(); i++) {
            Component text = this.rows.get(i).text();
            float scale = Math.min(1.0F, (float) textWidth / Math.max(1, font.width(text)));
            int top = y + i * ROW_HEIGHT + Math.round((ROW_HEIGHT - font.lineHeight * scale) / 2.0F);
            graphics.pose().pushPose();
            graphics.pose().translate(x + TEXT_OFFSET, top, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(font, text, 0, 0, 0xFFFFFFFF, true);
            graphics.pose().popPose();
        }
    }

    private static Object[] values(BladeAttunement star, BladeCombatStats stats) {
        double[] values = switch (star) {
            case DISCIDIA -> new double[]{stats.attackMultiplier()};
            case VICIO -> new double[]{1.0D / stats.cooldownMultiplier()};
            case EVORSIO -> new double[]{100.0D * (1.0D - stats.armorRemaining())};
            case ARMARA -> new double[]{100.0D * stats.wardRatio(), stats.strength(star)};
            case AEVITAS -> new double[]{100.0D * stats.leechRatio()};
            case LUCERNA -> new double[]{stats.targetRange() / BladeCombatStats.BASE_TARGET_RANGE};
            case FORNAX -> new double[]{stats.burnInterval() / 20.0D, stats.burnDamage(), stats.burnTicks() / 20.0D};
            case PELOTRIO -> new double[]{stats.echoes(), stats.echoRatio() * 100.0D};
            case OCTANS -> new double[]{stats.slowLevel(), stats.slowTicks() / 20.0D};
            case HOROLOGIUM -> new double[]{stats.freezeRadius(), BladeCombatStats.HOROLOGIUM_TICKS / 20.0D};
            case BOOTES -> new double[]{stats.targets(), stats.linkRange()};
            case MINERALIS -> new double[]{stats.caches()};
        };
        return Arrays.stream(values).mapToObj(BladeAttunementsTooltip::format).toArray();
    }

    private static void drawConstellation(GuiGraphics graphics, BaseConstellation star, float centerX, float centerY) {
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
        ColorWrapper color = star.getConstellationColor().brighter();
        RenderConstellationUtil.drawConstellationUI(color, star, graphics.pose(),
                x, y, gridSize, gridSize, 0.5F, () -> 1.0F, true, false);
    }

    private record Row(BladeAttunement attunement, Component text) {}
}
