package com.bittersnack.config

import com.bittersnack.BitterSnack
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

enum class AffectMode { BOTH, NATURAL, SNACK }

/** REMOVE: species yielding the EV can't spawn nearby. CAPPED: they get the strongest allowed reduction instead. */
enum class EvMode { REMOVE, CAPPED }

class BitterSnackConfigData(
    /**
     * Size of the Bitter Snack's area: a cube this many blocks each way, like a Poké Snack's (8 = 17×17×17).
     * A spawn zone whose centre is inside the cube is fully affected; for a Poké Snack that centre is the snack.
     */
    var radius: Int = 8,
    /** How long a placed Bitter Snack lasts, in minutes of game time. 0 or less means forever. */
    var durationMinutes: Double = 20.0,
    /** The strongest total reduction at one position, e.g. 10 means weights never drop below 1/10. */
    var maxReduction: Double = 10.0,
    /** BOTH, NATURAL (player spawner only) or SNACK (Poké Snack spawns only). */
    var affects: AffectMode = AffectMode.BOTH,
    /** How EV seasonings are reversed: REMOVE or CAPPED. */
    var evMode: EvMode = EvMode.REMOVE
)

object BitterSnackConfig {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("${BitterSnack.MOD_ID}.json")

    /** The active config. Normally set by [load]; the GameTest suite swaps it to test each setting. */
    @Volatile
    var current = BitterSnackConfigData()

    fun durationTicks(): Long = (current.durationMinutes * 60 * 20).toLong()

    /** Loads (or creates) the config file. Returns an error message if the file couldn't be read. */
    fun load(): String? {
        var error: String? = null
        val loaded = try {
            if (Files.exists(path)) {
                Files.newBufferedReader(path).use { gson.fromJson(it, BitterSnackConfigData::class.java) }
            } else {
                null
            }
        } catch (e: Exception) {
            BitterSnack.LOGGER.error("Could not read $path, using defaults", e)
            error = e.message ?: e.javaClass.simpleName
            null
        } ?: BitterSnackConfigData()

        // Gson can leave enums null for unknown names, and numbers can be out of range.
        loaded.radius = loaded.radius.coerceIn(1, 128)
        loaded.maxReduction = loaded.maxReduction.coerceAtLeast(1.0)
        @Suppress("SENSELESS_COMPARISON")
        if (loaded.affects == null) loaded.affects = AffectMode.BOTH
        @Suppress("SENSELESS_COMPARISON")
        if (loaded.evMode == null) loaded.evMode = EvMode.REMOVE
        current = loaded

        if (error == null) {
            try {
                Files.createDirectories(path.parent)
                Files.newBufferedWriter(path).use { gson.toJson(loaded, it) }
            } catch (e: Exception) {
                BitterSnack.LOGGER.warn("Could not write $path", e)
            }
        }
        return error
    }
}
