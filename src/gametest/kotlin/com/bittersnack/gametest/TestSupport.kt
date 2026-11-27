package com.bittersnack.gametest

import com.bittersnack.block.BitterSnackBlockEntity
import com.bittersnack.config.AffectMode
import com.bittersnack.config.BitterSnackConfig
import com.bittersnack.config.BitterSnackConfigData
import com.bittersnack.config.EvMode
import com.bittersnack.recipe.BitterBaitSeasoningProcessor
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterProfile
import com.bittersnack.spawning.BitterSnackDetector
import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.CobblemonBlocks
import com.cobblemon.mod.common.CobblemonItems
import com.cobblemon.mod.common.api.pokemon.PokemonProperties
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.api.pokemon.egg.EggGroup
import com.cobblemon.mod.common.api.pokemon.stats.Stat
import com.cobblemon.mod.common.api.spawning.SpawnCause
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail
import com.cobblemon.mod.common.api.spawning.position.calculators.SpawnablePositionCalculator.Companion.prioritizedAreaCalculators
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawnerFactory
import com.cobblemon.mod.common.api.spawning.spawner.Spawner
import com.cobblemon.mod.common.api.spawning.spawner.SpawningZoneInput
import com.cobblemon.mod.common.block.entity.PokeSnackBlockEntity
import com.cobblemon.mod.common.item.crafting.BaitSeasoningProcessor
import com.cobblemon.mod.common.pokemon.FormData
import com.cobblemon.mod.common.util.asIdentifierDefaultingNamespace
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.gametest.framework.GameTestAssertException
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import kotlin.math.abs
import kotlin.math.max

fun fail(message: String): Nothing = throw GameTestAssertException(message)

fun assertTrue(condition: Boolean, message: () -> String) {
    if (!condition) fail(message())
}

fun assertNear(expected: Float, actual: Float, what: String, tolerance: Float = 1e-4F) {
    val allowed = tolerance * max(1F, abs(expected))
    if (abs(expected - actual) > allowed) fail("$what: expected $expected but was $actual")
}

object TestSupport {
    val BUCKETS = listOf("common", "uncommon", "rare", "ultra-rare")

    // ---- items and profiles ----

    fun cobblemonItem(name: String): ItemStack {
        val item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cobblemon", name))
        if (item == Items.AIR) fail("Unknown Cobblemon item $name")
        return ItemStack(item)
    }

    /** A Bitter Snack item seasoned the same way the Campfire Pot does it. */
    fun bitterStack(vararg berries: String): ItemStack {
        val stack = ItemStack(BitterSnackRegistry.ITEM)
        BitterBaitSeasoningProcessor.apply(stack, berries.map(::cobblemonItem))
        return stack
    }

    /** A Poké Snack item seasoned with Cobblemon's own processor. */
    fun pokeSnackStack(vararg berries: String): ItemStack {
        val stack = ItemStack(CobblemonItems.POKE_SNACK)
        BaitSeasoningProcessor.apply(stack, berries.map(::cobblemonItem))
        return stack
    }

    fun profileOf(vararg berries: String): BitterProfile {
        val component = bitterStack(*berries).get(BitterSnackRegistry.BITTER_BAIT) ?: fail("No bitter_bait component")
        return BitterProfile.from(component.resolve())
    }

    fun form(species: String): FormData =
        PokemonSpecies.getByName(species)?.standardForm ?: fail("Species $species not loaded")

    fun detail(species: String): PokemonSpawnDetail = PokemonSpawnDetail().apply {
        pokemon = PokemonProperties.parse(species)
    }

    fun config(
        radius: Int = 16,
        maxReduction: Double = 10.0,
        affects: AffectMode = AffectMode.BOTH,
        evMode: EvMode = EvMode.REMOVE,
        durationMinutes: Double = 20.0
    ) = BitterSnackConfigData(radius, durationMinutes, maxReduction, affects, evMode)

    fun <T> withConfig(config: BitterSnackConfigData, block: () -> T): T {
        val previous = BitterSnackConfig.current
        BitterSnackConfig.current = config
        try {
            return block()
        } finally {
            BitterSnackConfig.current = previous
        }
    }

    // ---- world setup ----

    /** Centre of a test area, a few blocks into the test's own space. */
    fun center(helper: GameTestHelper): BlockPos = helper.absolutePos(BlockPos(4, 1, 4))

    /** Flat grass with open air above, so Cobblemon's grassland spawns can resolve. */
    fun prepareGround(level: ServerLevel, center: BlockPos, half: Int = 14) {
        for (x in -half..half) for (z in -half..half) {
            val ground = center.offset(x, -1, z)
            if (!level.getBlockState(ground).`is`(Blocks.STRUCTURE_BLOCK)) {
                if (!level.getBlockState(ground).`is`(Blocks.GRASS_BLOCK)) level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 2)
            }
            for (y in 0..10) {
                val air = center.offset(x, y, z)
                val state = level.getBlockState(air)
                if (!state.isAir && !state.`is`(Blocks.STRUCTURE_BLOCK)) level.setBlock(air, Blocks.AIR.defaultBlockState(), 2)
            }
        }
    }

    fun placeBitter(level: ServerLevel, pos: BlockPos, vararg berries: String): BitterSnackBlockEntity {
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 2)
        level.setBlock(pos, BitterSnackRegistry.BLOCK.defaultBlockState(), 3)
        val be = level.getBlockEntity(pos) as? BitterSnackBlockEntity ?: fail("No Bitter Snack block entity at $pos")
        be.initializeFromItemStack(bitterStack(*berries), level.gameTime)
        be.setChanged()
        return be
    }

    fun placePokeSnack(level: ServerLevel, pos: BlockPos, vararg berries: String): PokeSnackBlockEntity {
        level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 2)
        level.setBlock(pos, CobblemonBlocks.POKE_SNACK.defaultBlockState(), 3)
        val be = level.getBlockEntity(pos) as? PokeSnackBlockEntity ?: fail("No Poké Snack block entity at $pos")
        be.initializeFromItemStack(pokeSnackStack(*berries))
        be.setChanged()
        return be
    }

    fun remove(level: ServerLevel, vararg positions: BlockPos) {
        positions.forEach { level.removeBlock(it, false) }
    }

    // ---- spawners and weights ----

    class SpawnerUnderTest(val spawner: Spawner, val input: SpawningZoneInput)

    /** The real player spawner Cobblemon uses for natural spawns, with a zone centred on [center]. */
    fun naturalSpawner(helper: GameTestHelper, center: BlockPos): SpawnerUnderTest {
        val player = helper.makeMockServerPlayerInLevel()
        player.teleportTo(center.x + 0.5, center.y.toDouble(), center.z + 0.5)
        val spawner = PlayerSpawnerFactory.create(player)
        val config = Cobblemon.config
        val input = SpawningZoneInput(
            cause = SpawnCause(spawner, player),
            world = helper.level,
            baseX = center.x - config.spawningZoneDiameter / 2,
            baseY = center.y - config.spawningZoneHeight / 2,
            baseZ = center.z - config.spawningZoneDiameter / 2,
            length = config.spawningZoneDiameter,
            height = config.spawningZoneHeight,
            width = config.spawningZoneDiameter
        )
        return SpawnerUnderTest(spawner, input)
    }

    fun snackSpawner(snack: PokeSnackBlockEntity): SpawnerUnderTest {
        val spawner = snack.spawner
        return SpawnerUnderTest(spawner, spawner.getZoneInput(SpawnCause(spawner, null)))
    }

    /** Summed weight of every spawn detail across all buckets, built exactly the way the spawner builds it. */
    fun weights(sut: SpawnerUnderTest): Map<Pair<String, SpawnDetail>, Float> {
        val result = mutableMapOf<Pair<String, SpawnDetail>, Float>()
        val zone = Cobblemon.spawningZoneGenerator.generate(sut.spawner, sut.input)
        val positions = Cobblemon.areaSpawnablePositionResolver.resolve(sut.spawner, prioritizedAreaCalculators, zone)
        for (bucket in BUCKETS) {
            sut.spawner.selector.getTotalWeights(sut.spawner, bucket, positions).forEach { (detail, weight) ->
                result[bucket to detail] = weight
            }
        }
        return result
    }

    fun weightsWithout(sut: SpawnerUnderTest) = BitterSnackDetector.withoutBitterSnacks { weights(sut) }

    // ---- independent expectation ----

    /** What a Bitter Snack's seasonings should do, written out by hand rather than via BitterProfile. */
    class Expectation(
        val type: String? = null,
        val eggGroups: List<String> = emptyList(),
        val evStat: Stat? = null,
        val value: Float = 10F
    )

    fun formOf(detail: SpawnDetail): FormData? {
        val pokemonDetail = detail as? PokemonSpawnDetail ?: return null
        val species = pokemonDetail.pokemon.species?.let { PokemonSpecies.getByIdentifier(it.asIdentifierDefaultingNamespace()) }
            ?: return null
        return species.getForm(pokemonDetail.pokemon.aspects)
    }

    fun expectedFactor(detail: SpawnDetail, e: Expectation, maxReduction: Float = 10F, evMode: EvMode = EvMode.REMOVE): Float {
        val form = formOf(detail) ?: return 1F
        var factor = 1F
        var touched = false
        if (e.type != null && form.types.any { it.name.equals(e.type, ignoreCase = true) }) {
            factor /= e.value
            touched = true
        }
        val groups = e.eggGroups.mapNotNull { EggGroup.fromIdentifier(it) }
        if (groups.any { it in form.eggGroups }) {
            factor /= e.value
            touched = true
        }
        val evHit = e.evStat != null && (form.evYield[e.evStat] ?: 0) > 0
        if (evHit) {
            if (evMode == EvMode.REMOVE) return 0F
            factor /= maxReduction
            touched = true
        }
        return if (touched) max(factor, 1F / maxReduction) else 1F
    }

    fun speciesName(detail: SpawnDetail): String =
        (detail as? PokemonSpawnDetail)?.pokemon?.species ?: detail.javaClass.simpleName

    /**
     * Checks every spawn detail: after == before * expected. Requires at least [minAffected] details to change and
     * at least one to stay the same, so a test can't pass by accident on an empty or uniform spawn pool.
     */
    fun assertWeights(
        label: String,
        before: Map<Pair<String, SpawnDetail>, Float>,
        after: Map<Pair<String, SpawnDetail>, Float>,
        expected: (SpawnDetail) -> Float,
        minAffected: Int = 1,
        requireUnaffected: Boolean = true
    ): String {
        val positive = before.filter { it.value > 0F }
        assertTrue(positive.isNotEmpty()) { "$label: nothing can spawn in the test area" }
        var affected = 0
        var unaffected = 0
        val problems = mutableListOf<String>()
        for ((key, b) in positive) {
            val a = after[key] ?: 0F
            val exp = expected(key.second)
            val ratio = a / b
            if (abs(ratio - exp) > 1e-3F * max(1F, exp)) {
                problems += "${key.first}/${speciesName(key.second)}: weight ×$ratio, expected ×$exp"
            }
            if (exp != 1F) affected++ else unaffected++
        }
        assertTrue(problems.isEmpty()) { "$label: ${problems.size} wrong weights: ${problems.take(8).joinToString("; ")}" }
        assertTrue(affected >= minAffected) {
            "$label: only $affected of ${positive.size} spawn details were affected, needed $minAffected. " +
                "Species present: ${positive.keys.map { speciesName(it.second) }.distinct().take(30)}"
        }
        if (requireUnaffected) assertTrue(unaffected > 0) { "$label: every spawn detail was affected, test is not discriminating" }
        return "$label: $affected affected, $unaffected unaffected of ${positive.size}"
    }
}
