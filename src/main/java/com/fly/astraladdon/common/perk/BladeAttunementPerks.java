package com.fly.astraladdon.common.perk;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.component.BladeSlotsComponent;
import com.fly.astraladdon.common.lib.DataComponentsAA;
import com.fly.astraladdon.mixin.AccessorGemSocketData;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.component.DynamicModifiersComponent;
import hellfirepvp.astralsorcery.common.component.EnchantmentModifierComponent;
import hellfirepvp.astralsorcery.common.integration.IntegrationCurios;
import hellfirepvp.astralsorcery.common.item.DynamismGemItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import hellfirepvp.astralsorcery.common.perk.modifier.DynamicAttributeModifier;
import hellfirepvp.astralsorcery.common.perk.reader.PerkAttributeTypeReader;
import hellfirepvp.astralsorcery.common.perk.reader.ReaderFlatAttribute;
import hellfirepvp.astralsorcery.common.perk.tree.AbstractPerk;
import hellfirepvp.astralsorcery.common.perk.tree.perk.socket.GemSocketPerk;
import hellfirepvp.astralsorcery.common.perk.type.base.ModifierType;
import hellfirepvp.astralsorcery.common.perk.type.base.PerkAttributeType;
import hellfirepvp.astralsorcery.common.research.PlayerPerkData;
import hellfirepvp.astralsorcery.common.research.PlayerProgress;
import hellfirepvp.astralsorcery.common.research.ResearchHelper;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class BladeAttunementPerks {

    public static final List<Slot> NODES = List.of(
            new Slot(0, 0F, -11F), new Slot(3, 10F, -4F), new Slot(6, 6F, 9F),
            new Slot(9, -6F, 9F), new Slot(12, -10F, -4F));

    private static final DeferredRegister<PerkAttributeType> ATTRIBUTES =
            DeferredRegister.create(RegistriesAS.KEY_PERK_ATTRIBUTE_TYPES, AstralAddon.MODID);
    private static final DeferredRegister<PerkAttributeTypeReader.Type> READERS =
            DeferredRegister.create(RegistriesAS.KEY_PERK_ATTRIBUTE_TYPE_READERS, AstralAddon.MODID);
    private static final DeferredHolder<PerkAttributeType, PerkAttributeType> SLOTS =
            ATTRIBUTES.register("blade_slots", () -> PerkAttributeType.create(false));
    private static final Set<ResourceLocation> NODE_IDS = NODES.stream().map(Slot::id).collect(Collectors.toUnmodifiableSet());
    private static final RandomSource GEM_RANDOM = RandomSource.createThreadSafe();
    private static final int MAX_PRISM_SLOTS = 3;
    private static final int LEVELS_PER_SLOT = 10;
    private static final int MAX_LEVEL_SLOTS = 3;

    public static void register(IEventBus modBus) {
        READERS.register("blade_slots", () -> new PerkAttributeTypeReader.Type(SLOTS, new ReaderFlatAttribute(SLOTS, 0)));
        ATTRIBUTES.register(modBus);
        READERS.register(modBus);
    }

    public static MutableComponent slotTooltip(int slots) {
        DynamicAttributeModifier modifier = new DynamicAttributeModifier("astraladdon:blade_slots", SLOTS, ModifierType.ADDITION, slots);
        return SLOTS.get().getReader().orElseThrow().getDisplay(modifier, null, null)
                .withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false));
    }

    public static int slots(ItemStack stack) {
        BladeSlotsComponent component = stack.get(DataComponentsAA.BLADE_SLOTS);
        return component == null ? 0 : component.slots();
    }

    public static void rollGem(ItemStack gem) {
        if (gem.has(DataComponentsAA.BLADE_SLOTS)) return;
        if (removeLegacySlot(gem)) {
            // Old gems spent one native roll on a slot. Restore that roll without changing the others.
            DynamicModifiersComponent original = gem.get(DataComponentsAS.DYNAMIC_MODIFIERS);
            DynamicAttributeModifier replacement = DynamismGemModifierHelper.generateModifier(original.modifiers(), GEM_RANDOM);
            if (replacement != null) {
                gem.set(DataComponentsAS.DYNAMIC_MODIFIERS, original.add(replacement));
            }
        }
        gem.set(DataComponentsAA.BLADE_SLOTS, new BladeSlotsComponent(GEM_RANDOM.nextInt(4) == 0 ? 2 : 1, 1));
    }

    public static void rollPrism(ItemStack stack, RandomSource random) {
        int count = stack.getOrDefault(DataComponentsAS.ENCHANTMENT_MODIFIERS, EnchantmentModifierComponent.EMPTY)
                .modifiers().size();
        rollPrismSlots(stack, random, count);
        StellarManaPerks.rollPrism(stack, random, count);
    }

    // Already equipped items do not receive the normal inventory tick when loading an old world.
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerPerkData perks = ResearchManager.getProgress(player, LogicalSide.SERVER).getPerkData();
        for (AbstractPerk<?> perk : perks.getEffectGrantingPerks()) {
            if (!(perk instanceof GemSocketPerk socket)) continue;
            perks.getPerkData(socket).ifPresent(data -> {
                GemSocketPerk.Data updated = data.copy();
                ItemStack gem = ((AccessorGemSocketData) updated).astraladdon$getGemStack();
                if (gem.getItem() instanceof DynamismGemItem && !gem.has(DataComponentsAA.BLADE_SLOTS)) {
                    rollGem(gem);
                    ResearchHelper.updatePerkData(player, socket, data, updated);
                }
            });
        }
        for (ItemStack prism : IntegrationCurios.getCurio(player, stack -> stack.is(ItemsAS.ENCHANTMENT_AMULET))) {
            rollPrism(prism, player.getRandom());
        }
    }

    public static int capacity(ServerPlayer player) {
        PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
        PlayerPerkData perks = progress.getPerkData();
        int capacity = Math.min(MAX_LEVEL_SLOTS, perks.getPerkLevel(player, LogicalSide.SERVER) / LEVELS_PER_SLOT);
        for (AbstractPerk<?> perk : perks.getEffectGrantingPerks()) {
            if (perk instanceof GemSocketPerk socket) {
                capacity += slots(socket.getGemStack(progress));
            } else if (NODE_IDS.contains(perk.getKey())) {
                capacity++;
            }
        }
        for (ItemStack prism : IntegrationCurios.getCurio(player, stack -> stack.is(ItemsAS.ENCHANTMENT_AMULET))) {
            capacity += slots(prism);
        }
        return capacity;
    }

    private static void rollPrismSlots(ItemStack stack, RandomSource random, int count) {
        BladeSlotsComponent previous = stack.get(DataComponentsAA.BLADE_SLOTS);
        if (previous != null && previous.rolls() >= count) return;

        // Keep an existing +1 from the old single-roll system as the first successful roll.
        if (previous == null) {
            int retained = removeLegacySlot(stack) ? 1 : 0;
            previous = new BladeSlotsComponent(retained, retained);
        }
        int slots = previous.slots();
        for (int i = previous.rolls(); i < count && slots < MAX_PRISM_SLOTS; i++) {
            if (random.nextBoolean()) {
                slots++;
            }
        }
        stack.set(DataComponentsAA.BLADE_SLOTS, new BladeSlotsComponent(slots, count));
    }

    private static boolean removeLegacySlot(ItemStack stack) {
        DynamicModifiersComponent modifiers = stack.getOrDefault(DataComponentsAS.DYNAMIC_MODIFIERS, DynamicModifiersComponent.EMPTY);
        List<DynamicAttributeModifier> legacy = modifiers.modifiers().stream()
                .filter(mod -> mod.getAttributeType().is(SLOTS)).toList();
        if (legacy.isEmpty()) return false;
        stack.set(DataComponentsAS.DYNAMIC_MODIFIERS, modifiers.remove(legacy.toArray(DynamicAttributeModifier[]::new)));
        return true;
    }

    public record Slot(int index, float x, float y) {

        public ResourceLocation id() {
            return AstralSorcery.key("travel_" + this.index);
        }
    }
}
