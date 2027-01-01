package com.fly.astraladdon.common.perk;

import com.fly.astraladdon.common.component.PrismStarsComponent;
import com.fly.astraladdon.common.lib.DataComponentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.integration.IntegrationCurios;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.perk.tree.AbstractPerk;
import hellfirepvp.astralsorcery.common.research.PlayerPerkData;
import hellfirepvp.astralsorcery.common.research.PlayerProgress;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.LogicalSide;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class StellarManaPerks {

    public static final List<StarNode> NODES = List.of(
            new StarNode(15, 0F, -30F), new StarNode(21, 31F, -12F), new StarNode(27, 15F, 28F),
            new StarNode(33, -15F, 28F), new StarNode(39, -31F, -12F));

    private static final Set<ResourceLocation> NODE_IDS = NODES.stream().map(StarNode::id).collect(Collectors.toUnmodifiableSet());
    private static final int LEVELS_PER_STAR = 10;
    private static final int MAX_LEVEL_STARS = 3;

    public static int starCapacity(ServerPlayer player) {
        PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
        if (!progress.wasOnceAttuned()) return StellarMana.INITIAL_STARS;
        PlayerPerkData perks = progress.getPerkData();
        long stars = Math.min(MAX_LEVEL_STARS, perks.getPerkLevel(player, LogicalSide.SERVER) / LEVELS_PER_STAR);
        for (AbstractPerk<?> perk : perks.getEffectGrantingPerks()) {
            if (NODE_IDS.contains(perk.getKey())) {
                stars++;
            }
        }
        for (ItemStack prism : IntegrationCurios.getCurio(player, stack -> stack.is(ItemsAS.ENCHANTMENT_AMULET))) {
            stars += prism.getOrDefault(DataComponentsAA.PRISM_STARS, PrismStarsComponent.EMPTY).stars();
        }
        return (int) Math.min(StellarMana.MAX_DISPLAY_STARS, StellarMana.INITIAL_STARS + stars);
    }

    static void rollPrism(ItemStack stack, RandomSource random, int affixCount) {
        PrismStarsComponent previous = stack.getOrDefault(DataComponentsAA.PRISM_STARS, PrismStarsComponent.EMPTY);
        if (previous.rolls() >= affixCount) return;
        int stars = previous.stars();
        for (int i = previous.rolls(); i < affixCount; i++) {
            if (random.nextInt(10) < 7) {
                stars++;
            }
        }
        stack.set(DataComponentsAA.PRISM_STARS, new PrismStarsComponent(stars, affixCount));
    }

    public record StarNode(int index, float x, float y) {

        public ResourceLocation id() {
            return AstralSorcery.key("travel_" + this.index);
        }
    }
}
