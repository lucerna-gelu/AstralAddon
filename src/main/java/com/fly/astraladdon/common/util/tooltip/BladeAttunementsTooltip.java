package com.fly.astraladdon.common.util.tooltip;

import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.attunement.BladeCombatStats;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record BladeAttunementsTooltip(List<BladeSocket> slots, BladeCombatStats stats) implements TooltipComponent {

    public BladeAttunementsTooltip {
        slots = List.copyOf(slots);
    }

    public void appendStats(List<Component> lines) {
        lines.add(stat("damage", stats.damage()));
        lines.add(stat("speed", stats.cooldown() / 20.0));
        lines.add(stat("range", stats.targetRange()));
    }

    private static Component stat(String key, double value) {
        return Component.translatable("item.astraladdon.astral_blade.stat." + key, format(value))
                .withStyle(ChatFormatting.DARK_GREEN);
    }

    public static String format(double value) {
        if (!Double.isFinite(value)) return "∞";
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
