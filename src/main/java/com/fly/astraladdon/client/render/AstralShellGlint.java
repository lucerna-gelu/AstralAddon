package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.fly.astraladdon.common.item.AstralShellItem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import hellfirepvp.astralsorcery.common.item.base.ItemStackEquipmentReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

/**
 * Custom starlight foil RenderTypes registered as fixed buffers so Astral Shell's celestial glint
 * cleanly overrides vanilla's purple enchantment foil on blessed items and 3D worn armor.
 */
public final class AstralShellGlint {
    private static final ResourceLocation GLINT_TEXTURE = AstralAddon.key("textures/effect/astral_shell_glint.png");

    public static final RenderType ITEM_GLINT = RenderType.create(
            "astraladdon:astral_shell_item_glint",
            DefaultVertexFormat.POSITION_TEX,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_GLINT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(GLINT_TEXTURE, true, false))
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.EQUAL_DEPTH_TEST)
                    .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                    .setTexturingState(RenderStateShard.GLINT_TEXTURING)
                    .createCompositeState(false));

    public static final RenderType ENTITY_GLINT = RenderType.create(
            "astraladdon:astral_shell_entity_glint",
            DefaultVertexFormat.POSITION_TEX,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_GLINT_DIRECT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(GLINT_TEXTURE, true, false))
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.EQUAL_DEPTH_TEST)
                    .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                    .setTexturingState(RenderStateShard.ENTITY_GLINT_TEXTURING)
                    .createCompositeState(false));

    public static final RenderType ARMOR_GLINT = RenderType.create(
            "astraladdon:astral_shell_armor_glint",
            DefaultVertexFormat.POSITION_TEX,
            VertexFormat.Mode.QUADS,
            1536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ARMOR_ENTITY_GLINT_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(GLINT_TEXTURE, true, false))
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.EQUAL_DEPTH_TEST)
                    .setTransparencyState(RenderStateShard.GLINT_TRANSPARENCY)
                    .setTexturingState(RenderStateShard.ENTITY_GLINT_TEXTURING)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false));

    private static boolean customItemBlessed;

    private AstralShellGlint() {}

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(ITEM_GLINT);
        event.registerRenderBuffer(ENTITY_GLINT);
        event.registerRenderBuffer(ARMOR_GLINT);
    }

    public static void setCustomItemBlessed(boolean active) {
        customItemBlessed = active;
    }

    public static boolean isCustomItemBlessed() {
        return customItemBlessed;
    }

    public static VertexConsumer wrapFoil(MultiBufferSource buffers, RenderType baseType, boolean itemShader) {
        return VertexMultiConsumer.create(
                buffers.getBuffer(itemShader ? ITEM_GLINT : ENTITY_GLINT),
                buffers.getBuffer(baseType));
    }

    public static boolean isBlessedForRender(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var client = Minecraft.getInstance();
        Player local = client.player;
        if (local != null && AstralShellHandler.isBlessedItem(local, stack) && AstralShellItem.isEquipped(local)) {
            return true;
        }
        // Multiplayer support: check Astral Sorcery's equipment reference for other visible players.
        var level = client.level;
        if (level == null) return false;
        var ref = ItemStackEquipmentReference.getEquipmentReference(stack);
        if (ref == null) return false;
        Player owner = level.getPlayerByUUID(ref.getFirst());
        if (owner == null || owner == local || !AstralShellItem.isEquipped(owner)) return false;
        EquipmentSlot slot = ref.getSecond();
        if (slot == null) return false;
        ItemStack equipped = owner.getItemBySlot(slot);
        if (!ItemStack.isSameItemSameComponents(equipped, stack)) return false;
        return slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || stack.isDamageableItem();
    }
}
