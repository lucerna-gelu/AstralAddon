package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.guidingstar.GuidingStarDebugHelper;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.artifact.ArtifactType;
import hellfirepvp.astralsorcery.common.component.ArtifactComponent;
import hellfirepvp.astralsorcery.common.item.ArtifactItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

class CommandGuidingStar {

    static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("guiding_star")
                .then(stableArtifactSub())
                .then(stabilizeArtifactSub())
                .then(lumenRingSub())
                .then(focusRingSub());
    }

    static LiteralArgumentBuilder<CommandSourceStack> authorityDebug() {
        return Commands.literal("authority")
                .then(Commands.literal("grant")
                        .then(Commands.literal("sovereign").executes(CommandGuidingStar::grantSovereign))
                        .then(Commands.literal("spectral").executes(CommandGuidingStar::grantSpectral)))
                .then(Commands.literal("revoke")
                        .then(Commands.literal("sovereign").executes(CommandGuidingStar::revokeSovereign))
                        .then(Commands.literal("spectral").executes(CommandGuidingStar::revokeSpectral)));
    }

    private static int grantSovereign(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        AstralBladeBindings bindings = AstralBladeBindings.get(source.getServer());
        if (bindings.isCrowned(player.getUUID())) {
            source.sendFailure(Component.translatable("command.astraladdon.authority.sovereign.already_granted"));
            return 0;
        }
        if (bindings.getBlade(player.getUUID()) == null) {
            source.sendFailure(Component.translatable("message.astraladdon.crown.requires_blade"));
            return 0;
        }
        bindings.crown(player.getUUID());
        Sovereign.onCrownGranted(player);
        source.sendSuccess(() -> Component.translatable("command.astraladdon.authority.sovereign.granted"), false);
        return 1;
    }

    private static int revokeSovereign(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        if (!AstralBladeBindings.get(source.getServer()).uncrown(player)) {
            source.sendFailure(Component.translatable("command.astraladdon.uncrown.not_crowned"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.uncrown.success"), false);
        return 1;
    }

    private static int grantSpectral(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        if (!SpectralAuthority.grant(player)) {
            source.sendFailure(Component.translatable("message.astraladdon.spectral.already_granted"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.authority.spectral.granted"), false);
        return 1;
    }

    private static int revokeSpectral(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        if (!SpectralAuthority.revoke(player)) {
            source.sendFailure(Component.translatable("command.astraladdon.unspectral.not_granted"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.astraladdon.unspectral.success"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stableArtifactSub() {
        return Commands.literal("stable_artifact")
                .then(Commands.argument("type", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                RegistriesAS.REGISTRY_ARTIFACT_TYPES.keySet().stream()
                                        .map(id -> AstralSorcery.MODID.equals(id.getNamespace())
                                                ? id.getPath() : id.toString()),
                                builder))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            String raw = StringArgumentType.getString(ctx, "type");
                            ResourceLocation id = raw.contains(":")
                                    ? ResourceLocation.tryParse(raw)
                                    : ResourceLocation.tryBuild(AstralSorcery.MODID, raw);
                            ArtifactType type = id != null ? RegistriesAS.REGISTRY_ARTIFACT_TYPES.get(id) : null;
                            if (type == null) {
                                ctx.getSource().sendFailure(Component.translatable(
                                        "command.astraladdon.guiding_star.unknown_artifact", raw));
                                return 0;
                            }
                            ItemStack stack = ArtifactItem.create(type);
                            ArtifactComponent cmp = stack.get(DataComponentsAS.ARTIFACT);
                            if (cmp != null) {
                                stack.set(DataComponentsAS.ARTIFACT, cmp.changeStability(ArtifactStability.STABLE));
                            }
                            Component name = stack.getHoverName();
                            if (!player.getInventory().add(stack)) {
                                player.drop(stack, false);
                            }
                            ctx.getSource().sendSuccess(() -> name, false);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stabilizeArtifactSub() {
        return Commands.literal("stabilize_artifact").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return switch (GuidingStarDebugHelper.stabilizeNearestOrHeldArtifact(player)) {
                case DROPPED -> {
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "command.astraladdon.guiding_star.stabilized_dropped"), true);
                    yield 1;
                }
                case HELD -> {
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "command.astraladdon.guiding_star.stabilized_held"), true);
                    yield 1;
                }
                case NONE -> {
                    ctx.getSource().sendFailure(Component.translatable(
                            "command.astraladdon.guiding_star.no_unstable_artifact"));
                    yield 0;
                }
            };
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> lumenRingSub() {
        return Commands.literal("lumen_ring").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            int placed = GuidingStarDebugHelper.placeLumenRing(player);
            ctx.getSource().sendSuccess(() -> Component.translatable(
                    "command.astraladdon.guiding_star.lumen_ring_placed", placed), true);
            return placed;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> focusRingSub() {
        return Commands.literal("focus_ring").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            int linked = GuidingStarDebugHelper.placeFocusRing(player);
            ctx.getSource().sendSuccess(() -> Component.translatable(
                    "command.astraladdon.guiding_star.focus_ring_placed", linked), true);
            return linked;
        });
    }
}
