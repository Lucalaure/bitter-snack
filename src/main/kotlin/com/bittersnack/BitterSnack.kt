package com.bittersnack

import com.bittersnack.command.BitterSnackCommand
import com.bittersnack.config.BitterSnackConfig
import com.bittersnack.recipe.BitterBaitSeasoningProcessor
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterSnackDetector
import com.bittersnack.spawning.BitterSnackTracker
import com.cobblemon.mod.common.api.spawning.influence.detector.SpawningInfluenceDetector
import com.cobblemon.mod.common.item.crafting.SeasoningProcessor
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.minecraft.resources.ResourceLocation
import org.slf4j.LoggerFactory

object BitterSnack : ModInitializer {
    const val MOD_ID = "bittersnack"
    val LOGGER = LoggerFactory.getLogger(MOD_ID)

    fun id(path: String): ResourceLocation = ResourceLocation.fromNamespaceAndPath(MOD_ID, path)

    override fun onInitialize() {
        BitterSnackConfig.load()
        BitterSnackRegistry.init()

        // Campfire Pot recipes look processors up by name, so a datapack recipe can use "bitter_bait".
        SeasoningProcessor.processors[BitterBaitSeasoningProcessor.type] = BitterBaitSeasoningProcessor

        // Every spawn zone Cobblemon builds (player spawner and Poké Snack spawner alike) asks these detectors
        // for influences, so this one hook covers natural spawns and snack spawns.
        SpawningInfluenceDetector.detectors.add(BitterSnackDetector)

        BitterSnackTracker.init()
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> BitterSnackCommand.register(dispatcher) }

        LOGGER.info("Bitter Snack initialised")
    }
}
