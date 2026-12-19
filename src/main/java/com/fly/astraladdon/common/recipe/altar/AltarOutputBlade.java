package com.fly.astraladdon.common.recipe.altar;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.item.AstralBladeItem;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.mojang.serialization.MapCodec;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.altar.ActiveAltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarCraftingInput;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarRecipeOutputModifier;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AltarOutputBlade extends AltarRecipeOutputModifier {
    public static final AltarOutputBlade INSTANCE = new AltarOutputBlade();
    public static final DeferredRegister<Type<?>> REGISTER =
            DeferredRegister.create(RegistriesAS.KEY_ALTAR_OUTPUT_MODIFIER_TYPES, AstralAddon.MODID);
    private static final Type<AltarOutputBlade> TYPE = new Type<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    static {
        REGISTER.register("bind_blade", () -> TYPE);
    }

    private AltarOutputBlade() {}

    public static boolean canCraft(ActiveAltarRecipe active, ServerLevel level, TileAltar altar) {
        var id = active.getRecipeId();
        boolean forge = id.equals(AltarRecipesAA.ASTRAL_BLADE);
        boolean focus = AltarRecipesAA.isFocus(id);
        boolean recall = id.equals(AltarRecipesAA.RECALL);
        if (!forge && !focus && !recall && !id.equals(AltarRecipesAA.REFORGE)) {
            return true;
        }
        var owner = level.getServer().getPlayerList().getPlayer(active.getPlayerUUID());
        if (owner == null) {
            return false;
        }
        var bindings = AstralBladeBindings.get(level.getServer());
        var blade = bindings.getBlade(owner.getUUID());
        if (forge) {
            return blade == null;
        }
        if (recall) {
            return bindings.getStowedItem(owner.getUUID()) != null;
        }
        ItemStack center = altar.getTileData().getAltarInventory().getStackInSlot(4);
        if (blade == null || !AstralBladeItem.isBoundTo(center, level, owner.getUUID())) {
            owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.not_owner"), true);
            return false;
        }
        if (focus && bindings.focusedCount(owner.getUUID()) >= BladeAttunementPerks.capacity(owner)) {
            owner.displayClientMessage(Component.translatable("message.astraladdon.blade_attunement.full"), true);
            return false;
        }
        return true;
    }

    @Override
    public ItemStack modifyOutput(ItemStack output, AltarCraftingInput input, HolderLookup.Provider registries) {
        var altar = input.getAltar();
        if (altar == null || !(altar.getLevel() instanceof ServerLevel level)) {
            return output;
        }
        var active = altar.getTileData().getActiveRecipe().orElse(null);
        if (active == null) {
            return output;
        }
        var id = active.getRecipeId();
        var ownerId = active.getPlayerUUID();
        var bindings = AstralBladeBindings.get(level.getServer());
        var owner = input.getCraftingServerPlayer().orElse(null);
        if (owner == null) {
            return ItemStack.EMPTY;
        }
        if (id.equals(AltarRecipesAA.ASTRAL_BLADE)) {
            if (bindings.bind(ownerId, attributes(input.getGridInputs().get(4)))) {
                owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.bound"), true);
            }
        } else if (id.equals(AltarRecipesAA.RECALL)) {
            if (bindings.recall(ownerId)) {
                owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.recalled"), true);
            }
        } else if (id.equals(AltarRecipesAA.REFORGE)) {
            // The additional sword is still held by the altar here. The End event runs after it is consumed.
            var donor = active.getAdditionalInput(true, 0).getCapturedEntityUUID().map(level::getEntity).orElse(null);
            if (!(donor instanceof ItemEntity donorItem)) {
                return ItemStack.EMPTY;
            }
            bindings.finishUpgrade(ownerId, attributes(donorItem.getItem()), null);
            owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.reforged"), true);
        } else if (AltarRecipesAA.isFocus(id)) {
            var star = input.getFocusConstellation().map(BladeAttunement::forConstellation).orElse(null);
            var blade = bindings.getBlade(ownerId);
            if (star == null || blade == null) {
                return ItemStack.EMPTY;
            }
            bindings.finishUpgrade(ownerId, bindings.getAttributes(ownerId, blade), star);
            owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.expanded",
                    star.displayName(), bindings.focusedCount(ownerId),
                    BladeAttunementPerks.capacity(owner)), true);
        }
        // The binding summons the blade on the owner's next tick.
        return ItemStack.EMPTY;
    }

    private static CrystalAttributesComponent attributes(ItemStack sword) {
        return sword.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
    }

    @Override
    public ItemStack modifyOutputForDisplay(ItemStack output, AltarCraftingInput input, HolderLookup.Provider registries, long tick) {
        return output;
    }

    @Override
    public Type<?> getType() {
        return TYPE;
    }
}
