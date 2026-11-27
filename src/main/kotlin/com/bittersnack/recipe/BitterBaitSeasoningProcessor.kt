package com.bittersnack.recipe

import com.bittersnack.component.BitterBaitComponent
import com.bittersnack.registry.BitterSnackRegistry
import com.cobblemon.mod.common.CobblemonItemComponents
import com.cobblemon.mod.common.item.crafting.BaitSeasoningProcessor
import com.cobblemon.mod.common.item.crafting.SeasoningProcessor
import net.minecraft.world.item.ItemStack

/**
 * Seasoning processor `bitter_bait`. It runs Cobblemon's own [BaitSeasoningProcessor] so the collected bait IDs
 * match a Poké Snack exactly, then moves them from Cobblemon's BAIT_EFFECTS component into [BitterBaitComponent].
 */
object BitterBaitSeasoningProcessor : SeasoningProcessor {
    override val type = "bitter_bait"

    override fun apply(result: ItemStack, seasoning: List<ItemStack>) {
        BaitSeasoningProcessor.apply(result, seasoning)
        val ids = result.remove(CobblemonItemComponents.BAIT_EFFECTS)?.effects.orEmpty()
        result.set(BitterSnackRegistry.BITTER_BAIT, BitterBaitComponent(ids))
    }

    override fun consumesItem(seasoning: ItemStack) = BaitSeasoningProcessor.consumesItem(seasoning)
}
