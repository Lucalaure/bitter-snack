package com.bittersnack.gametest

import com.bittersnack.config.EvMode
import com.bittersnack.gametest.TestSupport.detail
import com.bittersnack.gametest.TestSupport.profileOf
import com.bittersnack.spawning.BitterInfluence
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/** Combining several snacks: cap, radius, EV modes. Uses the influence directly at chosen positions. */
class BitterInfluenceTests : FabricGameTest {
    private fun source(x: Int, vararg berries: String) = BitterInfluence.Source(BlockPos(x, 0, 0), profileOf(*berries))

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun stackingIsClampedByCap(helper: GameTestHelper) {
        val sources = listOf(source(0, "occa_berry"), source(1, "occa_berry"))
        val charmander = detail("charmander")
        assertNear(0.1F, BitterInfluence(sources, 16, 10F, EvMode.REMOVE).factorAt(charmander, BlockPos.ZERO), "cap 10")
        assertNear(0.01F, BitterInfluence(sources, 16, 1000F, EvMode.REMOVE).factorAt(charmander, BlockPos.ZERO), "cap 1000")
        assertNear(0.5F, BitterInfluence(sources, 16, 2F, EvMode.REMOVE).factorAt(charmander, BlockPos.ZERO), "cap 2")
        // A cap below 1 is treated as 1 (no reduction possible).
        assertNear(1F, BitterInfluence(sources, 16, 0.5F, EvMode.REMOVE).factorAt(charmander, BlockPos.ZERO), "cap 0.5")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun radiusBoundaryIsInclusive(helper: GameTestHelper) {
        val influence = BitterInfluence(listOf(source(0, "occa_berry")), 16, 10F, EvMode.REMOVE)
        val charmander = detail("charmander")
        assertNear(0.1F, influence.factorAt(charmander, BlockPos(16, 0, 0)), "exactly 16 away")
        assertNear(1F, influence.factorAt(charmander, BlockPos(17, 0, 0)), "17 away")
        assertNear(1F, influence.factorAt(charmander, BlockPos(10, 10, 10)), "17.3 away diagonally")
        assertNear(0.1F, influence.factorAt(charmander, BlockPos(9, 9, 9)), "15.6 away diagonally")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun onlyCoveringSnacksCount(helper: GameTestHelper) {
        val influence = BitterInfluence(listOf(source(0, "occa_berry"), source(40, "chilan_berry")), 16, 10F, EvMode.REMOVE)
        assertNear(0.1F, influence.factorAt(detail("charmander"), BlockPos.ZERO), "fire near occa")
        assertNear(1F, influence.factorAt(detail("rattata"), BlockPos.ZERO), "normal near occa only")
        assertNear(0.1F, influence.factorAt(detail("rattata"), BlockPos(40, 0, 0)), "normal near chilan")
        assertNear(1F, influence.factorAt(detail("charmander"), BlockPos(40, 0, 0)), "fire near chilan only")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun differentSnacksCombine(helper: GameTestHelper) {
        // Growlithe is Fire + Field: one fire snack and one field snack give 1/100 before the cap.
        val sources = listOf(source(0, "occa_berry"), source(2, "rawst_berry"))
        assertNear(0.01F, BitterInfluence(sources, 16, 1000F, EvMode.REMOVE).factorAt(detail("growlithe"), BlockPos.ZERO), "uncapped")
        assertNear(0.1F, BitterInfluence(sources, 16, 10F, EvMode.REMOVE).factorAt(detail("growlithe"), BlockPos.ZERO), "capped")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun evRemoveIgnoresCapAndCappedUsesIt(helper: GameTestHelper) {
        val sources = listOf(source(0, "tamato_berry"))
        assertNear(0F, BitterInfluence(sources, 16, 10F, EvMode.REMOVE).factorAt(detail("rattata"), BlockPos.ZERO), "REMOVE")
        assertNear(0.1F, BitterInfluence(sources, 16, 10F, EvMode.CAPPED).factorAt(detail("rattata"), BlockPos.ZERO), "CAPPED 10")
        assertNear(0.25F, BitterInfluence(sources, 16, 4F, EvMode.CAPPED).factorAt(detail("rattata"), BlockPos.ZERO), "CAPPED 4")
        assertNear(1F, BitterInfluence(sources, 16, 10F, EvMode.REMOVE).factorAt(detail("bulbasaur"), BlockPos.ZERO), "non-yielder")
        assertNear(1F, BitterInfluence(sources, 16, 10F, EvMode.REMOVE).factorAt(detail("rattata"), BlockPos(30, 0, 0)), "out of range")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "influence")
    fun unknownSpeciesIsUntouched(helper: GameTestHelper) {
        val influence = BitterInfluence(listOf(source(0, "occa_berry")), 16, 10F, EvMode.REMOVE)
        assertNear(1F, influence.factorAt(detail("definitely_not_a_pokemon"), BlockPos.ZERO), "unknown species")
        helper.succeed()
    }
}
