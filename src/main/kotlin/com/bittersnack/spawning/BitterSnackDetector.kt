package com.bittersnack.spawning

import com.bittersnack.config.AffectMode
import com.bittersnack.config.BitterSnackConfig
import com.cobblemon.mod.common.api.spawning.influence.SpawningZoneInfluence
import com.cobblemon.mod.common.api.spawning.influence.UnconditionalSpawningZoneInfluence
import com.cobblemon.mod.common.api.spawning.influence.detector.SpawningInfluenceDetector
import com.cobblemon.mod.common.api.spawning.spawner.Spawner
import com.cobblemon.mod.common.api.spawning.spawner.SpawningZoneInput
import com.cobblemon.mod.common.block.entity.PokeSnackBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.state.BlockState
import kotlin.math.sqrt

/**
 * Hooked into [SpawningInfluenceDetector.detectors]. Cobblemon's spawning zone generator calls this for every
 * zone it builds, for the player spawner (natural spawns) and for each Poké Snack's FixedAreaSpawner.
 */
object BitterSnackDetector : SpawningInfluenceDetector {
    /** Set by the debug command to compute "without bitter snacks" odds. */
    private val bypass = ThreadLocal.withInitial { false }

    fun <T> withoutBitterSnacks(block: () -> T): T {
        bypass.set(true)
        try {
            return block()
        } finally {
            bypass.set(false)
        }
    }

    fun isSnackSpawner(spawner: Spawner) = spawner is PokeSnackBlockEntity.Spawner

    override fun detectFromBlock(world: ServerLevel, pos: BlockPos, blockState: BlockState) =
        emptyList<SpawningZoneInfluence>()

    override fun detectFromInput(spawner: Spawner, input: SpawningZoneInput): List<SpawningZoneInfluence> {
        val influence = createInfluence(spawner, input) ?: return emptyList()
        return listOf(UnconditionalSpawningZoneInfluence(influence))
    }

    fun createInfluence(spawner: Spawner, input: SpawningZoneInput): BitterInfluence? {
        if (bypass.get()) return null

        val config = BitterSnackConfig.current
        val snack = isSnackSpawner(spawner)
        when (config.affects) {
            AffectMode.NATURAL -> if (snack) return null
            AffectMode.SNACK -> if (!snack) return null
            AffectMode.BOTH -> {}
        }

        val snacks = BitterSnackTracker.active(input.world)
        if (snacks.isEmpty()) return null

        // Keep snacks whose radius can reach any part of the zone.
        val center = input.getCenter()
        val halfDiagonal = sqrt(
            (input.length * input.length + input.height * input.height + input.width * input.width).toDouble()
        ) / 2.0
        val reach = config.radius + halfDiagonal
        val sources = snacks
            .filter { it.blockPos.getCenter().distanceToSqr(center) <= reach * reach }
            .map { BitterInfluence.Source(it.blockPos, it.profile()) }
            .filter { !it.profile.isEmpty }

        if (sources.isEmpty()) return null
        return BitterInfluence(sources, config.radius, config.maxReduction.toFloat(), config.evMode)
    }
}
