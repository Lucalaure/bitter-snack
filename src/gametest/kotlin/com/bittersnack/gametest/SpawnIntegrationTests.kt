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

    private fun isolated(helper: GameTestHelper, body: () -> Unit) {
        placed.clear()
        try {
            body()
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
        bitter(helper, c.offset(40, 0, 0), "chilan_berry")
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
     * Cobblemon picks a species by its HIGHEST weight over all positions in the zone. So when a Bitter Snack covers
     * only part of a zone, a species that can also spawn at an uncovered position is not reduced at all.
     * Each species must therefore come out either fully reduced or untouched, never in between.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "natural_partial")
    fun partialCoverageIsAllOrNothingPerSpecies(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c, half = 20)
        withConfig(config(radius = 3)) {
            bitter(helper, c.offset(4, 0, 4), "chilan_berry") // covers one corner of the 8-wide zone
            val sut = naturalSpawner(helper, c)
            val before = weightsWithout(sut)
            val after = weights(sut)
            var untouchedNormal = 0
            for ((key, b) in before) {
                if (b <= 0F) continue
                val ratio = (after[key] ?: 0F) / b
                val full = expectedFactor(key.second, Expectation(type = "normal"))
                assertTrue(abs(ratio - 1F) < 1e-3F || abs(ratio - full) < 1e-3F) {
                    "${TestSupport.speciesName(key.second)}: ratio $ratio is neither 1 nor $full"
                }
                if (full < 1F && abs(ratio - 1F) < 1e-3F) untouchedNormal++
            }
            assertTrue(untouchedNormal > 0) { "expected Normal species still spawnable outside the small radius to be untouched" }
            log("natural/partial coverage: $untouchedNormal normal details untouched because they can spawn outside the radius")
        }
    }

    /**
     * How far from a Poké Snack can a Bitter Snack sit and still fully reduce the snack's spawns with the default
     * radius? The snack's zone is 17x17x17 around it, and Cobblemon uses each species' highest weight in the zone.
     */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "snack_distance", timeoutTicks = 400)
    fun snackDistanceSweep(helper: GameTestHelper) = isolated(helper) {
        val c = center(helper); prepareGround(helper.level, c, half = 26)
        val pokeSnack = snack(helper, c, "chilan_berry")
        val sut = snackSpawner(pokeSnack)
        val e = Expectation(eggGroups = listOf("field"))
        val before = weightsWithout(sut)
        val results = mutableListOf<String>()
        var lastFull = -1
        var fullAtTwo = false
        withConfig(config(radius = 16)) {
            for (offset in 1..14) {
                val pos = c.offset(offset, 0, 0)
                bitter(helper, pos, "rawst_berry")
                val after = weights(sut)
                TestSupport.remove(helper.level, pos); placed.remove(pos)
                var reduced = 0
                var field = 0
                for ((key, b) in before) {
                    if (b <= 0F || expectedFactor(key.second, e) == 1F) continue
                    field++
                    if (abs((after[key] ?: 0F) / b - 0.1F) < 1e-3F) reduced++
                }
                if (field > 0 && reduced == field) lastFull = offset
                if (offset == 2) fullAtTwo = reduced == field && field > 0
                results += "$offset:$reduced/$field"
            }
        }
        log("snack distance sweep (blocks: field species fully reduced): ${results.joinToString(" ")}; full effect up to $lastFull blocks")
        assertTrue(fullAtTwo) { "Bitter Snack 2 blocks from a Poké Snack should fully apply: $results" }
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
