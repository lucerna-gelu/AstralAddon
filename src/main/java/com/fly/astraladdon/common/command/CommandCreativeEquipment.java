package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

final class CommandCreativeEquipment {
    private CommandCreativeEquipment() {}

    static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("creative_requirements")
                .executes(context -> report(context.getSource(), false))
                .then(Commands.argument("required", BoolArgumentType.bool()).executes(context -> {
                    CommandSourceStack source = context.getSource();
                    CreativeEquipmentRules.setRequirementsEnabled(source.getServer(),
                            BoolArgumentType.getBool(context, "required"));
                    return report(source, true);
                }));
    }

    private static int report(CommandSourceStack source, boolean broadcast) {
        boolean required = CreativeEquipmentRules.requirementsEnabled(source.getServer());
        String key = required ? "command.astraladdon.creative_requirements.enabled"
                : "command.astraladdon.creative_requirements.disabled";
        source.sendSuccess(() -> Component.translatable(key), broadcast);
        return required ? 1 : 0;
    }
}
