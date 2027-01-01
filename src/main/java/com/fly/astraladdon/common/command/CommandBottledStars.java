package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.event.handler.BottledStarsHandler;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

class CommandBottledStars {

    static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("bottled_stars")
                .then(Commands.literal("trigger").executes(CommandBottledStars::trigger));
    }

    private static int trigger(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        if (!BottledStarsHandler.canUse(player)) {
            source.sendFailure(Component.translatable("command.astraladdon.bottled_stars.needs_attunement"));
            return 0;
        }
        if (!BottledStarsHandler.activate(player)) {
            source.sendFailure(Component.translatable("command.astraladdon.bottled_stars.unavailable",
                    ModConfigAA.bottledStarsRescueStarCost()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.bottled_stars.triggered"), false);
        return 1;
    }
}
