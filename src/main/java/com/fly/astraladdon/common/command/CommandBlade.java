package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.crystal.CrystalProperty;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

class CommandBlade {

    static void register(LiteralArgumentBuilder<CommandSourceStack> blade) {
        blade.then(Commands.literal("summon").executes(CommandBlade::summonBlade))
                .then(Commands.literal("dismiss").executes(CommandBlade::dismissBlade))
                .then(Commands.literal("unbind")
                        .executes(ctx -> unbindBlade(ctx.getSource(), false))
                        .then(Commands.literal("confirm").executes(ctx -> unbindBlade(ctx.getSource(), true))))
                .then(Commands.literal("attunement")
                        .then(Commands.literal("set").then(constellation()
                                .executes(context -> changeAttunement(context, true))))
                        .then(Commands.literal("add").then(constellation()
                                .executes(context -> changeAttunement(context, false))))
                        .then(Commands.literal("open").then(constellation()
                                .executes(ctx -> openSlots(ctx, 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 10))
                                        .executes(ctx -> openSlots(ctx, IntegerArgumentType.getInteger(ctx, "count"))))))
                        .then(Commands.literal("clear").executes(context -> update(context.getSource(), null, true)))
                        .then(Commands.literal("list").executes(CommandBlade::listAttunements)))
                .then(Commands.literal("crystal")
                        .then(Commands.literal("set")
                                .then(Commands.literal("polish").then(tier(100)
                                        .executes(ctx -> setCrystal(ctx, CrystalPropertiesAS.CUT.get()))))
                                .then(Commands.literal("focus").then(tier(100)
                                        .executes(ctx -> setCrystal(ctx, CrystalPropertiesAS.STARLIGHT_FOCUS.get()))))
                                .then(Commands.literal("constellation").then(constellation().then(tier(10)
                                        .executes(CommandBlade::setConstellationFocus)))))
                        .then(Commands.literal("list").executes(CommandBlade::listCrystal))
                        .then(Commands.literal("clear").executes(ctx -> updateCrystal(ctx.getSource(), null, 0))));
    }

    // Test values may exceed crafted tiers; constellation focus scales exponentially per level.
    private static RequiredArgumentBuilder<CommandSourceStack, Integer> tier(int max) {
        return Commands.argument("level", IntegerArgumentType.integer(0, max));
    }

    private static int setConstellationFocus(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        BladeAttunement star = readConstellation(context);
        if (star == null) return 0;
        return setCrystal(context, CrystalPropertiesAS.getProperty(star.constellation()).orElseThrow().get());
    }

    private static int setCrystal(CommandContext<CommandSourceStack> context, CrystalProperty property)
            throws CommandSyntaxException {
        return updateCrystal(context.getSource(), property, IntegerArgumentType.getInteger(context, "level"));
    }

    private static int updateCrystal(CommandSourceStack source, @Nullable CrystalProperty property, int level)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        UUID id = bindings.getBlade(player.getUUID());
        if (id == null) return failure(source, "no_blade");
        CrystalAttributesComponent before = bindings.getAttributes(player.getUUID(), id);
        if (!bindings.changeCrystal(player, property, level)) return failure(source, "unavailable");
        if (property == null) {
            source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_crystal.cleared"), false);
        } else {
            source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_crystal.changed",
                    property.getName(level, player.tickCount), before.getAttributeTier(property), level), false);
        }
        return 1;
    }

    private static int listCrystal(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        UUID id = bindings.getBlade(player.getUUID());
        if (id == null) return failure(source, "no_blade");
        CrystalAttributesComponent attributes = bindings.getAttributes(player.getUUID(), id);
        List<Component> lines = new ArrayList<>();
        for (CrystalProperty property : BladeAttunement.crystalProperties()) {
            int value = attributes.getAttributeTier(property);
            if (value > 0) {
                lines.add(property.getName(value, player.tickCount).append(" " + value));
            }
        }
        source.sendSuccess(() -> lines.isEmpty() ? Component.translatable("command.astraladdon.blade_crystal.empty")
                : Component.translatable("command.astraladdon.blade_crystal.current",
                        ComponentUtils.formatList(lines, component -> component)), false);
        return 1;
    }

    private static int summonBlade(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        if (!AstralBladeHandler.summonBlade(source.getPlayerOrException())) {
            source.sendFailure(Component.translatable("command.astraladdon.summon_blade.failed"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.summon_blade.success"), false);
        return 1;
    }

    private static int dismissBlade(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        UUID id = AstralBladeBindings.get(source.getServer()).getBlade(player.getUUID());
        if (id == null) return failure(source, "no_blade");
        if (!(player.serverLevel().getEntity(id) instanceof AstralBladeEntity blade)
                || !AstralBladeHandler.stowBlade(player, blade)) {
            return failure(source, "cannot_stow");
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_attunement.dismissed"), false);
        return 1;
    }

    private static int unbindBlade(CommandSourceStack source, boolean confirmed) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!confirmed) {
            if (AstralBladeBindings.get(source.getServer()).getBlade(player.getUUID()) == null) {
                return failure(source, "no_blade");
            }
            source.sendFailure(Component.translatable("command.astraladdon.unbind_blade.warning",
                    "/astraladdon blade unbind confirm"));
            return 0;
        }
        if (!AstralBladeHandler.unbindBlade(player)) return failure(source, "no_blade");
        source.sendSuccess(() -> Component.translatable("command.astraladdon.unbind_blade.success"), false);
        return 1;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> constellation() {
        return Commands.argument("constellation", ResourceLocationArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                        Arrays.stream(BladeAttunement.values()).map(BladeAttunement::id), builder));
    }

    private static int changeAttunement(CommandContext<CommandSourceStack> context, boolean replace)
            throws CommandSyntaxException {
        BladeAttunement star = readConstellation(context);
        return star == null ? 0 : update(context.getSource(), star, replace);
    }

    @Nullable
    private static BladeAttunement readConstellation(CommandContext<CommandSourceStack> context) {
        ResourceLocation id = ResourceLocationArgument.getId(context, "constellation");
        BladeAttunement star = BladeAttunement.fromId(id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)
                ? AstralSorcery.key(id.getPath()) : id);
        if (star == null) {
            context.getSource().sendFailure(Component.translatable("command.astraladdon.blade_attunement.unknown", id.toString()));
        }
        return star;
    }

    private static int openSlots(CommandContext<CommandSourceStack> context, int count) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BladeAttunement star = readConstellation(context);
        if (star == null) return 0;
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        UUID id = bindings.getBlade(player.getUUID());
        if (id == null) return failure(source, "no_blade");
        if (!(player.serverLevel().getEntity(id) instanceof AstralBladeEntity blade)
                || blade.isAttuning() || !bindings.grantEmptySlots(player, star, count)) {
            return failure(source, "unavailable");
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_attunement.opened",
                star.displayName(), count), false);
        return count;
    }

    private static int update(CommandSourceStack source, @Nullable BladeAttunement star, boolean replace)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        UUID id = bindings.getBlade(player.getUUID());
        if (id == null) return failure(source, "no_blade");
        if (!(player.serverLevel().getEntity(id) instanceof AstralBladeEntity blade)
                || blade.isAttuning() || !bindings.changeAttunements(player, star, replace)) {
            return failure(source, "unavailable");
        }
        return displayAttunements(source, bindings, player);
    }

    private static int listAttunements(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        return bindings.getBlade(player.getUUID()) == null ? failure(source, "no_blade")
                : displayAttunements(source, bindings, player);
    }

    private static int displayAttunements(CommandSourceStack source, AstralBladeBindings bindings, ServerPlayer player) {
        EnumMap<BladeAttunement, Integer> filled = new EnumMap<>(BladeAttunement.class);
        EnumMap<BladeAttunement, Integer> empty = new EnumMap<>(BladeAttunement.class);
        for (BladeSocket slot : bindings.availableSlots(player)) {
            (slot.filled() ? filled : empty).merge(slot.star(), 1, Integer::sum);
        }
        if (filled.isEmpty() && empty.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_attunement.empty"), false);
        }
        displayCounts(source, "current", filled);
        displayCounts(source, "pending", empty);
        return 1;
    }

    private static void displayCounts(CommandSourceStack source, String key, EnumMap<BladeAttunement, Integer> counts) {
        if (counts.isEmpty()) return;
        source.sendSuccess(() -> Component.translatable("command.astraladdon.blade_attunement." + key,
                ComponentUtils.formatList(counts.keySet(), star -> star.displayName().copy()
                        .append(" ×" + counts.get(star)))), false);
    }

    private static int failure(CommandSourceStack source, String reason) {
        source.sendFailure(Component.translatable("command.astraladdon.blade_attunement." + reason));
        return 0;
    }
}
