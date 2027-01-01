package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.event.handler.StellarManaHandler;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.perk.StellarManaPerks;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Locale;

class CommandStellarMana {

    static LiteralArgumentBuilder<CommandSourceStack> mana() {
        return Commands.literal("mana")
                .executes(CommandStellarMana::status)
                .then(Commands.literal("status").executes(CommandStellarMana::status))
                .then(Commands.literal("fill")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(CommandStellarMana::fillAll))
                .then(Commands.literal("stars")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("fill").executes(CommandStellarMana::fillStars))
                        .then(Commands.literal("set").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, Integer.MAX_VALUE))
                                .executes(CommandStellarMana::setStars)))
                        .then(Commands.literal("max").then(Commands.argument("count", IntegerArgumentType.integer(1, StellarMana.MAX_STAR_CAPACITY))
                                .executes(CommandStellarMana::setStarCapacity))))
                .then(Commands.literal("glimmer")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("fill").executes(CommandStellarMana::fillGlimmer))
                        .then(Commands.literal("set").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, Integer.MAX_VALUE))
                                .executes(CommandStellarMana::setGlimmer)))
                        .then(Commands.literal("max").then(Commands.argument("capacity", IntegerArgumentType.integer(1))
                                .executes(CommandStellarMana::setGlimmerCapacity))))
                .then(Commands.literal("reset")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(CommandStellarMana::resetCapacity))
                .then(Commands.literal("numbers").executes(context -> setNumbers(context, null))
                        .then(Commands.literal("on").executes(context -> setNumbers(context, true)))
                        .then(Commands.literal("off").executes(context -> setNumbers(context, false))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("mana")
                .then(Commands.literal("fx").then(Commands.argument("style", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(StellarManaSpendEffect.Style.values())
                                        .map(StellarManaSpendEffect.Style::serializedName), builder))
                        .executes(CommandStellarMana::previewEffect)));
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana state = StellarManaHandler.currentState(player);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int fillAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana state = StellarManaHandler.currentState(player);
        StellarMana filled = state.withMana(state.capacity(), player.getRandom())
                .withStars(state.starCapacity(), player.getRandom());
        player.setData(AttachmentsAA.STELLAR_MANA, filled);
        source.sendSuccess(() -> current(filled), false);
        return 1;
    }

    private static int fillStars(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana state = StellarManaHandler.currentState(player);
        StellarMana filled = state.withStars(state.starCapacity(), player.getRandom());
        player.setData(AttachmentsAA.STELLAR_MANA, filled);
        source.sendSuccess(() -> current(filled), false);
        return 1;
    }

    private static int fillGlimmer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana state = StellarManaHandler.currentState(player);
        StellarMana filled = state.withMana(state.capacity(), player.getRandom());
        player.setData(AttachmentsAA.STELLAR_MANA, filled);
        source.sendSuccess(() -> current(filled), false);
        return 1;
    }

    private static int setStars(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana previous = StellarManaHandler.currentState(player);
        double amount = DoubleArgumentType.getDouble(context, "amount");
        if (amount > previous.starCapacity()) {
            source.sendFailure(Component.translatable("command.astraladdon.mana.stars_over_capacity", previous.starCapacity()));
            return 0;
        }
        StellarMana state = previous.withStars(amount, player.getRandom());
        player.setData(AttachmentsAA.STELLAR_MANA, state);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int setGlimmer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana previous = StellarManaHandler.currentState(player);
        double amount = DoubleArgumentType.getDouble(context, "amount");
        if (amount > previous.capacity()) {
            source.sendFailure(Component.translatable("command.astraladdon.mana.over_capacity", previous.capacity()));
            return 0;
        }
        StellarMana state = previous.withMana(amount, player.getRandom());
        player.setData(AttachmentsAA.STELLAR_MANA, state);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int setStarCapacity(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        int count = IntegerArgumentType.getInteger(context, "count");
        StellarMana state = player.getData(AttachmentsAA.STELLAR_MANA).withStarCapacity(count, true);
        player.setData(AttachmentsAA.STELLAR_MANA, state);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int setGlimmerCapacity(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        int capacity = IntegerArgumentType.getInteger(context, "capacity");
        StellarMana previous = player.getData(AttachmentsAA.STELLAR_MANA);
        StellarMana state = previous.withCapacities(capacity, previous.starCapacity(), true);
        player.setData(AttachmentsAA.STELLAR_MANA, state);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int resetCapacity(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        int starCapacity = StellarManaPerks.starCapacity(player);
        StellarMana state = player.getData(AttachmentsAA.STELLAR_MANA).withStarCapacity(starCapacity, false);
        player.setData(AttachmentsAA.STELLAR_MANA, state);
        source.sendSuccess(() -> current(state), false);
        return 1;
    }

    private static int setNumbers(CommandContext<CommandSourceStack> context, @Nullable Boolean visible) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        StellarMana previous = player.getData(AttachmentsAA.STELLAR_MANA);
        boolean enabled = visible == null ? !previous.showNumbers() : visible;
        player.setData(AttachmentsAA.STELLAR_MANA, previous.showNumbers(enabled));
        source.sendSuccess(() -> Component.translatable(enabled ? "command.astraladdon.mana.numbers_on"
                : "command.astraladdon.mana.numbers_off"), false);
        return 1;
    }

    private static int previewEffect(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        String name = StringArgumentType.getString(context, "style");
        StellarManaSpendEffect.Style style = StellarManaSpendEffect.Style.byName(name);
        if (style == null) {
            source.sendFailure(Component.translatable("command.astraladdon.mana.unknown_fx", name));
            return 0;
        }
        StellarMana state = StellarManaHandler.currentState(player);
        if (style.isStarPool()) {
            double before = Math.max(state.displayStarUnit(), state.stars());
            double after = Math.max(0.0D, before - state.displayStarUnit());
            new StellarManaSpendEffect(style, before, after, state.starCapacity(), state.skyOrderSeed()).sendEffect(player);
        } else {
            double sample = Math.max(10.0D, state.capacity() * 0.08D);
            double before = Math.max(sample, state.mana());
            double after = Math.max(0.0D, before - sample);
            new StellarManaSpendEffect(style, before, after, state.capacity(), state.glimmerOrderSeed()).sendEffect(player);
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.mana.fx_played", style.serializedName()), false);
        return 1;
    }

    private static Component current(StellarMana state) {
        return Component.translatable("command.astraladdon.mana.status",
                String.format(Locale.ROOT, "%.2f", state.stars()), state.starCapacity(),
                String.format(Locale.ROOT, "%.2f", state.mana()), state.capacity());
    }
}
