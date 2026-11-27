package com.bittersnack.gametest

import com.bittersnack.BitterSnack
import com.bittersnack.config.AffectMode
import com.bittersnack.config.EvMode
import com.bittersnack.gametest.TestSupport.Expectation
import com.bittersnack.gametest.TestSupport.assertWeights
import com.bittersnack.gametest.TestSupport.center
import com.bittersnack.gametest.TestSupport.config
import com.bittersnack.gametest.TestSupport.expectedFactor
import com.bittersnack.gametest.TestSupport.formOf
import com.bittersnack.gametest.TestSupport.naturalSpawner
import com.bittersnack.gametest.TestSupport.placeBitter
import com.bittersnack.gametest.TestSupport.placePokeSnack
import com.bittersnack.gametest.TestSupport.prepareGround
import com.bittersnack.gametest.TestSupport.snackSpawner
import com.bittersnack.gametest.TestSupport.weights
import com.bittersnack.gametest.TestSupport.weightsWithout
import com.bittersnack.gametest.TestSupport.withConfig
import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.api.pokemon.stats.Stats
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail
import com.cobblemon.mod.common.api.spawning.spawner.PokeSnackSpawnerFactory
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import kotlin.math.abs
import kotlin.math.max

/**
 * End-to-end: real Cobblemon spawners build their spawn zones (which calls our detector), and every spawn
 * detail's weight is compared with and without Bitter Snacks. Each test has its own batch so they never overlap.
 */
class SpawnIntegrationTests : FabricGameTest {
    private val placed = mutableListOf<BlockPos>()

    /** Runs with the default config (not whatever config file the test server has) and cleans up placed snacks. */
    private fun isolated(helper: GameTestHelper, body: () -> Unit) {
        placed.clear()
        try {
            withConfig(config()) { body() }
            helper.succeed()
        } finally {
            TestSupport.remove(helper.level, *placed.toTypedArray())
            placed.clear()
        }
    }

    private fun bitter(helper: GameTestHelper, pos: BlockPos, vararg berries: String) =
        placeBitter(helper.level, pos, *berries).also { placed += pos }

    private fun snack(helper: GameTestHelper, pos: BlockPos, vararg berries: String) =
        placePokeSnack(helper.level, pos, *berries).also { placed += pos }

    private fun log(message: String) = BitterSnack.LOGGER.info("[gametest] $message")

    // ---- natural spawns ----

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_type")
    fun naturalTypeReduced(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        bitter(helper, c, "chilan_berry") // Normal
        val sut = naturalSpawner(helper, c)
        val e = Expectation(type = "normal")
        log(assertWeights("natural/normal", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_egg")
    fun naturalEggGroupReduced(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        bitter(helper, c, "rawst_berry") // Field
        val sut = naturalSpawner(helper, c)
        val e = Expectation(eggGroups = listOf("field"))
        log(assertWeights("natural/field", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_egg_multi")
    fun naturalTwoGroupBerryReduced(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        bitter(helper, c, "chesto_berry") // Human-Like, Flying
        val sut = naturalSpawner(helper, c)
        val e = Expectation(eggGroups = listOf("human_like", "flying"))
        log(assertWeights("natural/humanlike+flying", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_ev_remove")
    fun naturalEvRemoved(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        withConfig(config(evMode = EvMode.REMOVE)) {
            bitter(helper, c, "tamato_berry") // Speed EV
            val sut = naturalSpawner(helper, c)
            val e = Expectation(evStat = Stats.SPEED)
            val after = weights(sut)
            log(assertWeights("natural/ev-remove", weightsWithout(sut), after, { expectedFactor(it, e, evMode = EvMode.REMOVE) }))
            assertTrue(after.any { it.value == 0F }) { "no species was removed" }
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_ev_capped")
    fun naturalEvCapped(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        withConfig(config(evMode = EvMode.CAPPED, maxReduction = 4.0)) {
            bitter(helper, c, "tamato_berry")
            val sut = naturalSpawner(helper, c)
            val e = Expectation(evStat = Stats.SPEED)
            log(assertWeights("natural/ev-capped", weightsWithout(sut), weights(sut),
                { expectedFactor(it, e, maxReduction = 4F, evMode = EvMode.CAPPED) }))
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_three")
    fun naturalThreeSeasoningsMirrorCobblemon(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        // Occa (fire) is the first type, so Chilan (normal) is ignored; Rawst adds Field.
        bitter(helper, c, "occa_berry", "chilan_berry", "rawst_berry")
        val sut = naturalSpawner(helper, c)
        val e = Expectation(type = "fire", eggGroups = listOf("field"))
        log(assertWeights("natural/occa+chilan+rawst", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_cap")
    fun naturalStackedSnacksAreCapped(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        bitter(helper, c, "chilan_berry")
        bitter(helper, c.offset(2, 0, 0), "chilan_berry")
        val sut = naturalSpawner(helper, c)
        val e = Expectation(type = "normal")
        withConfig(config(maxReduction = 10.0)) {
            log(assertWeights("natural/2x chilan cap 10", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
        }
        withConfig(config(maxReduction = 1000.0)) {
            // Two snacks each ÷10 → ÷100 when the cap allows it.
            log(assertWeights("natural/2x chilan cap 1000", weightsWithout(sut), weights(sut), {
                val single = expectedFactor(it, e, maxReduction = 1000F)
                if (single == 1F) 1F else single * single
            }))
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_range")
    fun naturalOutOfRangeHasNoEffect(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        bitter(helper, c.offset(20, 0, 0), "chilan_berry")
        val sut = naturalSpawner(helper, c)
        log(assertWeights("natural/out of range", weightsWithout(sut), weights(sut), { 1F }, minAffected = 0))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_none")
    fun noBitterSnackMeansNoChange(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        val sut = naturalSpawner(helper, c)
        log(assertWeights("natural/no snack", weightsWithout(sut), weights(sut), { 1F }, minAffected = 0))
    }

    /**
     * A natural spawn zone is affected as a whole when its centre is inside the Bitter Snack's cube, so a snack
     * at the very corner of the cube (8,0,8) still reduces every matching species fully, and one at 9 does nothing.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_edge")
    fun naturalZoneEdgeIsAllOrNothing(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c, half = 20)
        val sut = naturalSpawner(helper, c)
        val e = Expectation(type = "normal")
        val before = weightsWithout(sut)

        val corner = c.offset(8, 0, 8)
        bitter(helper, corner, "chilan_berry")
        log(assertWeights("natural/corner (8,0,8)", before, weights(sut), { expectedFactor(it, e) }))
        TestSupport.remove(helper.level, corner); placed.remove(corner)

        val outside = c.offset(9, 0, 0)
        bitter(helper, outside, "chilan_berry")
        log(assertWeights("natural/outside (9,0,0)", before, weights(sut), { 1F }, minAffected = 0))
    }

    /**
     * Moves a Bitter Snack away from a Poké Snack one block at a time. With the default area (8 blocks, like a
     * Poké Snack) it must fully apply at 1–8 blocks and not at all from 9 blocks on: no partial in-between.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "snack_distance", timeoutTicks = 400)
    fun snackDistanceSweep(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c, half = 26)
        val pokeSnack = snack(helper, c, "chilan_berry")
        val sut = snackSpawner(pokeSnack)
        val e = Expectation(eggGroups = listOf("field"))
        val before = weightsWithout(sut)
        val results = mutableListOf<String>()
        val wrong = mutableListOf<String>()
        for (offset in 1..14) {
            for (pos in listOf(c.offset(offset, 0, 0), c.offset(-offset, 0, offset.coerceAtMost(8)))) {
                bitter(helper, pos, "rawst_berry")
                val after = weights(sut)
                TestSupport.remove(helper.level, pos); placed.remove(pos)
                var reduced = 0
                var unchanged = 0
                var field = 0
                for ((key, b) in before) {
                    if (b <= 0F || expectedFactor(key.second, e) == 1F) continue
                    field++
                    val ratio = (after[key] ?: 0F) / b
                    if (abs(ratio - 0.1F) < 1e-3F) reduced++
                    if (abs(ratio - 1F) < 1e-3F) unchanged++
                }
                val shouldApply = offset <= 8
                val ok = field > 0 && if (shouldApply) reduced == field else unchanged == field
                val label = "${pos.x - c.x},${pos.z - c.z}:$reduced/$field"
                results += label
                if (!ok) wrong += label
            }
        }
        log("snack distance sweep (dx,dz: field species reduced/total): ${results.joinToString(" ")}")
        assertTrue(wrong.isEmpty()) { "expected full effect within 8 blocks and none beyond; wrong at $wrong" }
    }

    // ---- Poké Snack spawns ----

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "snack_egg")
    fun snackSpawnerReduced(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        val pokeSnack = snack(helper, c, "chilan_berry") // attracts Normal x10
        bitter(helper, c.offset(2, 0, 0), "rawst_berry") // repels Field
        val sut = snackSpawner(pokeSnack)
        val e = Expectation(eggGroups = listOf("field"))
        log(assertWeights("snack/field", weightsWithout(sut), weights(sut), { expectedFactor(it, e) }))
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "snack_cancel")
    fun matchingBitterSnackCancelsPokeSnack(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        val pokeSnack = snack(helper, c, "chilan_berry") // Normal x10
        bitter(helper, c.offset(2, 0, 0), "chilan_berry") // Normal ÷10
        val seasoned = snackSpawner(pokeSnack)

        // The same spawner setup with no seasonings, built by Cobblemon's own factory at the same spot.
        val plainSpawner = PokeSnackSpawnerFactory.create(
            PokeSnackSpawnerFactory.Context(
                world = helper.level, pos = c, horizontalRadius = 8, verticalRadius = 8,
                maxPokemonPerChunk = Cobblemon.config.pokeSnackPokemonPerChunk,
                name = "bitter_snack_test_plain", baitEffects = emptyList()
            )
        )
        val plain = TestSupport.SpawnerUnderTest(plainSpawner, seasoned.input)

        val seasonedWithBitter = weights(seasoned)
        val unseasoned = weightsWithout(plain)
        val seasonedWithout = weightsWithout(seasoned)

        // Normal species: snack x10 then bitter ÷10 = back to the unseasoned weight.
        var normalChecked = 0
        for ((key, base) in unseasoned) {
            if (base <= 0F || key.second !is PokemonSpawnDetail) continue
            val form = formOf(key.second) ?: continue
            val withBoth = seasonedWithBitter[key] ?: continue
            assertTrue(abs(withBoth - base) <= 1e-3F * max(1F, base)) {
                "${TestSupport.speciesName(key.second)}: unseasoned $base, snack+bitter $withBoth"
            }
            if (form.types.any { it.name.equals("normal", ignoreCase = true) }) {
                normalChecked++
                val snackOnly = seasonedWithout[key] ?: 0F
                assertTrue(abs(snackOnly - base * 10F) <= 1e-3F * base * 10F) {
                    "${TestSupport.speciesName(key.second)}: snack alone should be x10 ($base → $snackOnly)"
                }
            }
        }
        assertTrue(normalChecked > 0) { "no Normal-type species in the test area" }
        log("snack/cancel: $normalChecked normal details back to unseasoned weight")
    }

    // ---- affects mode ----

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "mode_natural")
    fun naturalModeLeavesSnacksAlone(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        val pokeSnack = snack(helper, c, "chilan_berry")
        bitter(helper, c.offset(2, 0, 0), "rawst_berry")
        val e = Expectation(eggGroups = listOf("field"))
        withConfig(config(affects = AffectMode.NATURAL)) {
            val snackSut = snackSpawner(pokeSnack)
            log(assertWeights("mode NATURAL/snack", weightsWithout(snackSut), weights(snackSut), { 1F }, minAffected = 0))
            val naturalSut = naturalSpawner(helper, c)
            log(assertWeights("mode NATURAL/natural", weightsWithout(naturalSut), weights(naturalSut), { expectedFactor(it, e) }))
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "mode_snack")
    fun snackModeLeavesNaturalAlone(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c)
        val pokeSnack = snack(helper, c, "chilan_berry")
        bitter(helper, c.offset(2, 0, 0), "rawst_berry")
        val e = Expectation(eggGroups = listOf("field"))
        withConfig(config(affects = AffectMode.SNACK)) {
            val naturalSut = naturalSpawner(helper, c)
            log(assertWeights("mode SNACK/natural", weightsWithout(naturalSut), weights(naturalSut), { 1F }, minAffected = 0))
            val snackSut = snackSpawner(pokeSnack)
            log(assertWeights("mode SNACK/snack", weightsWithout(snackSut), weights(snackSut), { expectedFactor(it, e) }))
        }
    }
}
