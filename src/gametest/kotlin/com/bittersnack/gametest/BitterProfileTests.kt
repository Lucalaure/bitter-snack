package com.bittersnack.gametest

import com.bittersnack.gametest.TestSupport.bitterStack
import com.bittersnack.gametest.TestSupport.form
import com.bittersnack.gametest.TestSupport.pokeSnackStack
import com.bittersnack.gametest.TestSupport.profileOf
import com.bittersnack.recipe.BitterBaitSeasoningProcessor
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterProfile
import com.cobblemon.mod.common.CobblemonItemComponents
import com.cobblemon.mod.common.api.fishing.SpawnBait
import com.cobblemon.mod.common.api.fishing.SpawnBait.Effects
import com.cobblemon.mod.common.api.pokemon.stats.Stats
import com.cobblemon.mod.common.item.crafting.BaitSeasoningProcessor
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Seasoning → profile → per-species factor, against Cobblemon's real bait data. No world needed. */
class BitterProfileTests : FabricGameTest {
    private fun effect(type: ResourceLocation, sub: String, value: Double) =
        SpawnBait.Effect(type, ResourceLocation.withDefaultNamespace(sub), 1.0, value)

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun processorCollectsSameIdsAsCobblemon(helper: GameTestHelper) {
        val bitter = bitterStack("occa_berry", "rawst_berry", "aguav_berry")
        val poke = pokeSnackStack("occa_berry", "rawst_berry", "aguav_berry")
        val bitterIds = bitter.get(BitterSnackRegistry.BITTER_BAIT)?.effects ?: fail("bitter_bait missing")
        val pokeIds = poke.get(CobblemonItemComponents.BAIT_EFFECTS)?.effects ?: fail("Cobblemon bait_effects missing")
        assertTrue(bitterIds.isNotEmpty()) { "no bait ids collected" }
        assertTrue(bitterIds == pokeIds) { "ids differ: bitter=$bitterIds poke=$pokeIds" }
        assertTrue(bitter.get(CobblemonItemComponents.BAIT_EFFECTS) == null) {
            "Bitter Snack still carries Cobblemon's BAIT_EFFECTS (would show the attract tooltip)"
        }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun processorConsumesSameItemsAsCobblemon(helper: GameTestHelper) {
        for (name in listOf("occa_berry", "rawst_berry", "tamato_berry", "aguav_berry", "oran_berry")) {
            val stack = TestSupport.cobblemonItem(name)
            assertTrue(BitterBaitSeasoningProcessor.consumesItem(stack) == BaitSeasoningProcessor.consumesItem(stack)) {
                "consumesItem differs for $name"
            }
        }
        val stick = ItemStack(Items.STICK)
        assertTrue(!BitterBaitSeasoningProcessor.consumesItem(stick)) { "stick should not be consumed" }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun onlyFirstTypeSeasoningCounts(helper: GameTestHelper) {
        assertTrue(profileOf("occa_berry", "chilan_berry").typing?.type?.name.equals("fire", ignoreCase = true)) { "occa first should give fire" }
        assertTrue(profileOf("chilan_berry", "occa_berry").typing?.type?.name.equals("normal", ignoreCase = true)) { "chilan first should give normal" }
        // Second type is ignored entirely: a normal-only species is unaffected when fire comes first.
        assertNear(1F, profileOf("occa_berry", "chilan_berry").evaluate(form("rattata")).factor, "rattata under occa+chilan")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun stackedSameTypeIsNotMultiplied(helper: GameTestHelper) {
        val result = profileOf("occa_berry", "occa_berry", "occa_berry").evaluate(form("charmander"))
        assertNear(0.1F, result.factor, "charmander under 3x occa")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun onlyFirstMatchingEggGroupCounts(helper: GameTestHelper) {
        // Cheri = fairy x10, grass x10. Hoppip is in both groups but only one applies, like Cobblemon.
        val hoppip = form("hoppip")
        assertTrue(hoppip.eggGroups.size >= 2) { "hoppip egg groups ${hoppip.eggGroups}" }
        assertNear(0.1F, profileOf("cheri_berry").evaluate(hoppip).factor, "hoppip under cheri")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun typeAndEggGroupMultiply(helper: GameTestHelper) {
        // Growlithe: Fire type, Field egg group. Cobblemon applies both multipliers, so the inverse does too.
        assertNear(0.01F, profileOf("occa_berry", "rawst_berry").evaluate(form("growlithe")).factor, "growlithe under occa+rawst")
        assertNear(0.1F, profileOf("occa_berry", "rawst_berry").evaluate(form("charmander")).factor, "charmander (fire, not field)")
        assertNear(1F, profileOf("occa_berry", "rawst_berry").evaluate(form("squirtle")).factor, "squirtle")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun nonReversibleEffectsAreIgnored(helper: GameTestHelper) {
        assertTrue(profileOf("aguav_berry").isEmpty) { "nature berry should give an empty profile" }
        val others = listOf(
            Effects.SHINY_REROLL, Effects.IV, Effects.NATURE, Effects.BITE_TIME, Effects.LEVEL_RAISE,
            Effects.RARITY_BUCKET, Effects.GENDER_CHANCE, Effects.HIDDEN_ABILITY_CHANCE, Effects.ALPHA_CHANCE,
            Effects.FRIENDSHIP, Effects.SIZE, Effects.MARK_CHANCE, Effects.DROPS_REROLL
        ).map { effect(it, "fire", 10.0) }
        assertTrue(BitterProfile.from(others).isEmpty) { "non-weight effects produced a profile" }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun valuesAtOrBelowOneAreIgnored(helper: GameTestHelper) {
        assertTrue(BitterProfile.from(listOf(effect(Effects.TYPING, "fire", 1.0))).isEmpty) { "typing 1.0" }
        assertTrue(BitterProfile.from(listOf(effect(Effects.TYPING, "fire", 0.5))).isEmpty) { "typing 0.5 would boost" }
        assertTrue(BitterProfile.from(listOf(effect(Effects.EGG_GROUP, "field", 1.0))).isEmpty) { "egg group 1.0" }
        // Mirror first-only: a weak first typing blocks a strong second one, as in Cobblemon.
        val weakFirst = BitterProfile.from(listOf(effect(Effects.TYPING, "fire", 0.5), effect(Effects.TYPING, "water", 10.0)))
        assertTrue(weakFirst.typing == null) { "second typing must not be used" }
        // A weak first matching egg group wins first-match and applies nothing.
        val growlithe = form("growlithe")
        val weakEgg = BitterProfile.from(listOf(effect(Effects.EGG_GROUP, "field", 0.5), effect(Effects.EGG_GROUP, "field", 10.0)))
        assertNear(1F, weakEgg.evaluate(growlithe).factor, "weak first egg group")
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun unknownSubcategoriesAreSafe(helper: GameTestHelper) {
        val profile = BitterProfile.from(listOf(
            effect(Effects.TYPING, "not_a_type", 10.0),
            effect(Effects.EGG_GROUP, "not_a_group", 10.0),
            SpawnBait.Effect(Effects.TYPING, null, 1.0, 10.0)
        ))
        assertTrue(profile.isEmpty) { "unknown subcategories should not create effects" }
        helper.succeed()
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "profile")
    fun evSeasoningFlagsYieldingSpecies(helper: GameTestHelper) {
        val profile = profileOf("tamato_berry") // EV: Speed
        assertTrue(profile.evStat == Stats.SPEED) { "tamato should map to SPEED, was ${profile.evStat}" }
        val rattata = form("rattata")
        val bulbasaur = form("bulbasaur")
        assertTrue((rattata.evYield[Stats.SPEED] ?: 0) > 0) { "test data: rattata should yield speed" }
        assertTrue((bulbasaur.evYield[Stats.SPEED] ?: 0) == 0) { "test data: bulbasaur should not yield speed" }
        assertTrue(profile.evaluate(rattata).evExcluded) { "rattata should be excluded" }
        assertTrue(!profile.evaluate(bulbasaur).evExcluded) { "bulbasaur should not be excluded" }
        helper.succeed()
    }
}
