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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

public class AltarOutputBlade extends AltarRecipeOutputModifier {

    public static final AltarOutputBlade INSTANCE = new AltarOutputBlade();
    public static final DeferredRegister<Type<?>> REGISTER =
            DeferredRegister.create(RegistriesAS.KEY_ALTAR_OUTPUT_MODIFIER_TYPES, AstralAddon.MODID);

    private static final Type<AltarOutputBlade> TYPE = new Type<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    static {
        REGISTER.register("bind_blade", () -> TYPE);
    }

    private AltarOutputBlade() {}

    public static boolean canCraft(ActiveAltarRecipe active, ServerLevel level, TileAltar altar) {
        ResourceLocation id = active.getRecipeId();
        boolean forge = id.equals(AltarRecipesAA.ASTRAL_BLADE);
        boolean focus = AltarRecipesAA.isFocus(id);
        boolean recall = id.equals(AltarRecipesAA.RECALL);
        if (!forge && !focus && !recall && !id.equals(AltarRecipesAA.REFORGE)) {
            return true;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(active.getPlayerUUID());
        if (owner == null) {
            return false;
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        UUID blade = bindings.getBlade(owner.getUUID());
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
        TileAltar altar = input.getAltar();
        if (altar == null || !(altar.getLevel() instanceof ServerLevel level)) {
            return output;
        }
        ActiveAltarRecipe active = altar.getTileData().getActiveRecipe().orElse(null);
        if (active == null) {
            return output;
        }
        ResourceLocation id = active.getRecipeId();
        UUID ownerId = active.getPlayerUUID();
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        ServerPlayer owner = input.getCraftingServerPlayer().orElse(null);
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
            // The additional sword is still held by the altar here; the end event runs after it is consumed.
            Entity donor = active.getAdditionalInput(true, 0).getCapturedEntityUUID().map(level::getEntity).orElse(null);
            if (!(donor instanceof ItemEntity donorItem)) {
                return ItemStack.EMPTY;
            }
            bindings.finishUpgrade(ownerId, attributes(donorItem.getItem()), null);
            owner.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.reforged"), true);
        } else if (AltarRecipesAA.isFocus(id)) {
            BladeAttunement star = input.getFocusConstellation().map(BladeAttunement::forConstellation).orElse(null);
            UUID blade = bindings.getBlade(ownerId);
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

    @Override
    public ItemStack modifyOutputForDisplay(ItemStack output, AltarCraftingInput input, HolderLookup.Provider registries, long tick) {
        return output;
    }

    @Override
    public Type<?> getType() {
        return TYPE;
    }

    private static CrystalAttributesComponent attributes(ItemStack sword) {
        return sword.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
    }
}
