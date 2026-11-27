package com.bittersnack.gametest

import com.bittersnack.config.EvMode
import com.bittersnack.gametest.TestSupport.detail
import com.bittersnack.gametest.TestSupport.profileOf
import com.bittersnack.spawning.BitterInfluence
import com.bittersnack.spawning.BitterSnackDetector
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/** Combining several snacks (cap, EV modes) and the exact shape of the area. */
class BitterInfluenceTests : FabricGameTest {
    private fun source(x: Int, vararg berries: String) = BitterInfluence.Source(BlockPos(x, 0, 0), profileOf(*berries))

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun stackingIsClampedByCap(helper: GameTestHelper) {
        val sources = listOf(source(0, "occa_berry"), source(1, "occa_berry"))
        val charmander = detail("charmander")
        assertNear(0.1F, BitterInfluence(sources, 10F, EvMode.REMOVE).factorFor(charmander), "cap 10")
        assertNear(0.01F, BitterInfluence(sources, 1000F, EvMode.REMOVE).factorFor(charmander), "cap 1000")
        assertNear(0.5F, BitterInfluence(sources, 2F, EvMode.REMOVE).factorFor(charmander), "cap 2")
        // A cap below 1 is treated as 1 (no reduction possible).
        assertNear(1F, BitterInfluence(sources, 0.5F, EvMode.REMOVE).factorFor(charmander), "cap 0.5")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun areaIsACubeLikeAPokeSnack(helper: GameTestHelper) {
        val snack = BlockPos(100, 64, 100)
        fun covers(dx: Int, dy: Int, dz: Int, radius: Int = 8) = BitterSnackDetector.covers(snack, snack.offset(dx, dy, dz), radius)
        assertTrue(covers(0, 0, 0)) { "own position" }
        assertTrue(covers(8, 0, 0) && covers(-8, 0, 0) && covers(0, 0, 8) && covers(0, 0, -8)) { "faces at 8" }
        assertTrue(covers(0, 8, 0) && covers(0, -8, 0)) { "8 up and down" }
        assertTrue(covers(8, 8, 8) && covers(-8, -8, -8)) { "cube corners at 8 (a sphere would exclude these)" }
        assertTrue(!covers(9, 0, 0) && !covers(0, 9, 0) && !covers(0, 0, -9)) { "9 is outside" }
        assertTrue(!covers(9, 9, 9)) { "beyond the corner" }
        assertTrue(covers(12, 0, 0, radius = 12) && !covers(13, 0, 0, radius = 12)) { "custom radius" }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun differentSnacksCombine(helper: GameTestHelper) {
        // Growlithe is Fire + Field: one fire snack and one field snack give 1/100 before the cap.
        val sources = listOf(source(0, "occa_berry"), source(2, "rawst_berry"))
        assertNear(0.01F, BitterInfluence(sources, 1000F, EvMode.REMOVE).factorFor(detail("growlithe")), "uncapped")
        assertNear(0.1F, BitterInfluence(sources, 10F, EvMode.REMOVE).factorFor(detail("growlithe")), "capped")
        assertNear(0.1F, BitterInfluence(sources, 1000F, EvMode.REMOVE).factorFor(detail("charmander")), "fire only")
        assertNear(1F, BitterInfluence(sources, 1000F, EvMode.REMOVE).factorFor(detail("squirtle")), "neither")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun evRemoveIgnoresCapAndCappedUsesIt(helper: GameTestHelper) {
        val sources = listOf(source(0, "tamato_berry"))
        assertNear(0F, BitterInfluence(sources, 10F, EvMode.REMOVE).factorFor(detail("rattata")), "REMOVE")
        assertNear(0.1F, BitterInfluence(sources, 10F, EvMode.CAPPED).factorFor(detail("rattata")), "CAPPED 10")
        assertNear(0.25F, BitterInfluence(sources, 4F, EvMode.CAPPED).factorFor(detail("rattata")), "CAPPED 4")
        assertNear(1F, BitterInfluence(sources, 10F, EvMode.REMOVE).factorFor(detail("bulbasaur")), "non-yielder")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun unknownSpeciesIsUntouched(helper: GameTestHelper) {
        val influence = BitterInfluence(listOf(source(0, "occa_berry")), 10F, EvMode.REMOVE)
        assertNear(1F, influence.factorFor(detail("definitely_not_a_pokemon")), "unknown species")
        helper.succeed()
    }
}
