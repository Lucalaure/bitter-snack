package com.bittersnack.spawning

import com.bittersnack.config.EvMode
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail
import com.cobblemon.mod.common.api.spawning.influence.SpawningInfluence
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition
import net.minecraft.core.BlockPos
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * One influence per spawn zone, combining every Bitter Snack that covers the zone (see [BitterSnackDetector]).
 * It applies to the whole zone: Cobblemon picks each species by its highest weight anywhere in the zone, so
 * reducing only some positions would make the effect depend on distance in a surprising way.
 *
 * Factors from all covering snacks multiply, then the total is clamped so it never goes below `1 / maxReduction`.
 * With [EvMode.REMOVE], an EV match sets the weight to 0 and ignores the cap.
 */
class BitterInfluence(
    val sources: List<Source>,
    maxReduction: Float,
    val evMode: EvMode
) : SpawningInfluence {
    class Source(val pos: BlockPos, val profile: BitterProfile)

    private val minFactor = 1F / max(maxReduction, 1F)

    /** Per-detail factor. Lives only as long as this zone, so data reloads are picked up. */
    private val cache = ConcurrentHashMap<SpawnDetail, Float>()

    /** The multiplier applied to [detail] in this zone; also used by the tests. */
    fun factorFor(detail: SpawnDetail): Float = cache.getOrPut(detail) { compute(detail) }

    private fun compute(detail: SpawnDetail): Float {
        val form = BitterProfile.formOf(detail) ?: return 1F
        var factor = 1F
        var evExcluded = false
        var touched = false
        for (source in sources) {
            val result = source.profile.evaluate(form)
            if (result.isNeutral) continue
            touched = true
            factor *= result.factor
            if (result.evExcluded) evExcluded = true
        }
        if (!touched) return 1F
        if (evExcluded) {
            if (evMode == EvMode.REMOVE) return 0F
            factor *= minFactor
        }
        return max(factor, minFactor)
    }

    override fun affectWeight(detail: SpawnDetail, spawnablePosition: SpawnablePosition, weight: Float): Float {
        if (weight <= 0F) return weight
        return weight * factorFor(detail)
    }
}
