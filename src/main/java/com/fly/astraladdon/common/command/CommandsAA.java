package com.fly.astraladdon.common.command;

import com.fly.astraladdon.AstralAddon;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public class CommandsAA {

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(AstralAddon.MODID);

        LiteralArgumentBuilder<CommandSourceStack> blade = Commands.literal("blade")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS));
        CommandBlade.register(blade);
        root.then(blade);

        root.then(CommandStellarMana.mana());
        root.then(Commands.literal("debug")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(CommandGuidingStar.authorityDebug())
                .then(CommandBottledStars.debug())
                .then(CommandCreativeEquipment.debug())
                .then(CommandGuidingStar.debug())
                .then(CommandStellarMana.debug()));
        event.getDispatcher().register(root);
    }
}
