package com.fly.astraladdon.common.command;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class CommandsAA {

    private CommandsAA() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var root = Commands.literal(AstralAddon.MODID);

        var blade = Commands.literal("blade")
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
