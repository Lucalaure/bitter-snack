package com.bittersnack.client

import com.bittersnack.block.BitterSnackBlockEntity
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterDescriptions
import com.bittersnack.spawning.BitterProfile
import com.cobblemon.mod.common.CobblemonItemComponents
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.renderer.RenderType
import net.minecraft.network.chat.Component

object BitterSnackClient : ClientModInitializer {
    override fun onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(BitterSnackRegistry.BLOCK, RenderType.cutout())

        // Reuses Cobblemon's Poké Snack model (tintindex 0) and item texture, tinted.
        ColorProviderRegistry.BLOCK.register({ _, view, pos, _ ->
            val blockEntity = if (view != null && pos != null) view.getBlockEntity(pos) as? BitterSnackBlockEntity else null
            blockEntity?.tint() ?: BitterSnackBlockEntity.BASE_TINT
        }, BitterSnackRegistry.BLOCK)

        ColorProviderRegistry.ITEM.register({ stack, layer ->
            if (layer != 0) -1
            else 0xFF000000.toInt() or BitterSnackBlockEntity.tintFor(stack.get(CobblemonItemComponents.FOOD_COLOUR))
        }, BitterSnackRegistry.ITEM)

        ItemTooltipCallback.EVENT.register { stack, _, _, lines ->
            if (!stack.`is`(BitterSnackRegistry.ITEM)) return@register
            val component = stack.get(BitterSnackRegistry.BITTER_BAIT)
            val profile = component?.let { BitterProfile.from(it.resolve()) } ?: BitterProfile.EMPTY

            if (profile.isEmpty) {
                lines += Component.translatable("bittersnack.tooltip.unseasoned").withStyle(ChatFormatting.DARK_GRAY)
                return@register
            }

            lines += Component.translatable("bittersnack.tooltip.header").withStyle(ChatFormatting.DARK_GREEN)
            if (Screen.hasShiftDown()) {
                // The EV line wording depends on the server's evMode, which the client doesn't know, so it says "repels".
                BitterDescriptions.describe(profile, null).forEach { lines += Component.literal(" ").append(it) }
            } else {
                lines += Component.translatable("bittersnack.tooltip.hold_shift").withStyle(ChatFormatting.DARK_GRAY)
            }
        }
    }
}
