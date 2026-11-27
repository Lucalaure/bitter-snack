package com.bittersnack.spawning

import com.bittersnack.config.EvMode
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail
import com.cobblemon.mod.common.api.spawning.influence.SpawningInfluence
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition
import net.minecraft.core.BlockPos
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * One influence per spawn zone that combines every Bitter Snack near that zone. Each spawn position only takes
 * the snacks within [radius] of it. Their factors multiply, then the total is clamped so it never goes below
 * `1 / maxReduction`. With [EvMode.REMOVE], an EV match sets the weight to 0 and ignores the cap.
 */
class BitterInfluence(
    val sources: List<Source>,
    radius: Int,
    maxReduction: Float,
    val evMode: EvMode
) : SpawningInfluence {
    class Source(val pos: BlockPos, val profile: BitterProfile)

    private val radiusSq = radius.toDouble() * radius
    private val minFactor = 1F / max(maxReduction, 1F)

    /** Per-detail results for each source. Lives only as long as this zone, so data reloads are picked up. */
    private val cache = ConcurrentHashMap<SpawnDetail, Array<BitterProfile.Result>>()

    private fun resultsFor(detail: SpawnDetail): Array<BitterProfile.Result> = cache.getOrPut(detail) {
        val form = BitterProfile.formOf(detail)
        Array(sources.size) { i -> if (form == null) BitterProfile.Result.NEUTRAL else sources[i].profile.evaluate(form) }
    }

    /** The multiplier applied to [detail] at [position]; also used by the debug command. */
    fun factorAt(detail: SpawnDetail, position: BlockPos): Float {
        val results = resultsFor(detail)
        var factor = 1F
        var evExcluded = false
        var touched = false
        for (i in sources.indices) {
            if (position.distSqr(sources[i].pos) > radiusSq) continue
            val result = results[i]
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
        return weight * factorAt(detail, spawnablePosition.position)
    }
}
