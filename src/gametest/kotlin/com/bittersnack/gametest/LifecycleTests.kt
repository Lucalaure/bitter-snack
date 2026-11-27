package com.bittersnack.gametest

import com.bittersnack.block.BitterSnackBlockEntity
import com.bittersnack.gametest.TestSupport.center
import com.bittersnack.gametest.TestSupport.config
import com.bittersnack.gametest.TestSupport.naturalSpawner
import com.bittersnack.gametest.TestSupport.placeBitter
import com.bittersnack.gametest.TestSupport.prepareGround
import com.bittersnack.gametest.TestSupport.weights
import com.bittersnack.gametest.TestSupport.weightsWithout
import com.bittersnack.gametest.TestSupport.withConfig
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterSnackTracker
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/** Tracking, expiry and persistence: the parts that decide whether a snack is still active. */
class LifecycleTests : FabricGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "life_tracker")
    fun trackerFollowsPlacementAndRemoval(helper: GameTestHelper) {
        val level = helper.level
        val pos = center(helper)
        val be = placeBitter(level, pos, "chilan_berry")
        assertTrue(be in BitterSnackTracker.active(level)) { "placed snack not tracked" }
        level.removeBlock(pos, false)
        assertTrue(be !in BitterSnackTracker.active(level)) { "removed snack still tracked" }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "life_expiry", timeoutTicks = 200)
    fun expiresAfterConfiguredTime(helper: GameTestHelper) {
        val level = helper.level
        val pos = center(helper)
        // 0.05 minutes = 60 ticks.
        val be = withConfig(config(durationMinutes = 0.05)) { placeBitter(level, pos, "chilan_berry") }
        assertTrue(be.expiresAt == level.gameTime + 60) { "expiresAt ${be.expiresAt}, gameTime ${level.gameTime}" }
        helper.runAfterDelay(30) {
            assertTrue(level.getBlockState(pos).`is`(BitterSnackRegistry.BLOCK)) { "expired too early" }
        }
        helper.runAfterDelay(100) {
            assertTrue(level.getBlockState(pos).isAir) { "snack still there after its duration" }
            assertTrue(be !in BitterSnackTracker.active(level)) { "expired snack still tracked" }
            helper.succeed()
        }
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "life_forever")
    fun zeroDurationNeverExpires(helper: GameTestHelper) {
        val level = helper.level
        val pos = center(helper)
        val be = withConfig(config(durationMinutes = 0.0)) { placeBitter(level, pos, "chilan_berry") }
        assertTrue(be.expiresAt == BitterSnackBlockEntity.NEVER_EXPIRES) { "expiresAt ${be.expiresAt}" }
        assertTrue(!be.isExpired(Long.MAX_VALUE)) { "should never expire" }
        level.removeBlock(pos, false)
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "life_expired_inactive")
    fun expiredSnackStopsAffectingSpawnsImmediately(helper: GameTestHelper) {
        val level = helper.level
        val c = center(helper)
        prepareGround(level, c)
        val be = placeBitter(level, c, "chilan_berry")
        try {
            be.expiresAt = level.gameTime - 1 // expired, not yet removed by its tick
            assertTrue(be !in BitterSnackTracker.active(level)) { "expired snack counted as active" }
            val sut = naturalSpawner(helper, c)
            TestSupport.assertWeights("expired snack", weightsWithout(sut), weights(sut), { 1F }, minAffected = 0)
        } finally {
            level.removeBlock(c, false)
        }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "life_persist")
    fun saveAndLoadKeepsSeasoningsAndTimer(helper: GameTestHelper) {
        val level = helper.level
        val pos = center(helper)
        val be = placeBitter(level, pos, "occa_berry", "rawst_berry", "tamato_berry")
        try {
            val tag = be.saveWithoutMetadata(level.registryAccess())
            val copy = BitterSnackBlockEntity(pos, be.blockState)
            copy.loadWithComponents(tag, level.registryAccess())
            assertTrue(copy.bitterBait == be.bitterBait) { "bait ids lost: ${copy.bitterBait} vs ${be.bitterBait}" }
            assertTrue(copy.expiresAt == be.expiresAt) { "timer lost: ${copy.expiresAt} vs ${be.expiresAt}" }
            val a = copy.profile()
            val b = be.profile()
            assertTrue(a.typing == b.typing && a.eggGroups == b.eggGroups && a.evStat == b.evStat) { "profile changed after reload" }
            val item = be.toItemStack()
            assertTrue(item.get(BitterSnackRegistry.BITTER_BAIT) == be.bitterBait) { "pick-block item lost seasonings" }
        } finally {
            level.removeBlock(pos, false)
        }
        helper.succeed()
    }
}
