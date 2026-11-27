package com.bittersnack.command

import com.bittersnack.config.BitterSnackConfig
import com.bittersnack.spawning.BitterDescriptions
import com.bittersnack.spawning.BitterSnackDetector
import com.bittersnack.spawning.BitterSnackTracker
import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.api.spawning.SpawnCause
import com.cobblemon.mod.common.api.spawning.position.calculators.SpawnablePositionCalculator.Companion.prioritizedAreaCalculators
import com.cobblemon.mod.common.api.spawning.spawner.Spawner
import com.cobblemon.mod.common.api.spawning.spawner.SpawningZoneInput
import com.cobblemon.mod.common.block.entity.PokeSnackBlockEntity
import com.cobblemon.mod.common.command.argument.SpawnBucketArgumentType
import com.cobblemon.mod.common.util.spawner
import com.mojang.brigadier.Command
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.context.CommandContext
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.Mth
import kotlin.math.sqrt

/**
 * Debug commands (permission level 2):
 * - `/bittersnack info`: Bitter Snacks near you, which ones cover your position, their effects and time left.
 * - `/bittersnack compare natural <bucket>`: natural spawn odds at your position, without vs with Bitter Snacks.
 * - `/bittersnack compare snack <bucket>`: the nearest Poké Snack's spawn odds, without vs with Bitter Snacks.
 * - `/bittersnack reload`: reloads config/bittersnack.json.
 */
object BitterSnackCommand {
    private const val SNACK_SEARCH_RADIUS = 24
    private const val MAX_LINES = 20

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("bittersnack")
                .requires { it.hasPermission(2) }
                .then(Commands.literal("info").executes { info(it.source.playerOrException) })
                .then(Commands.literal("reload").executes(::reload))
                .then(
                    Commands.literal("compare")
                        .then(Commands.literal("natural").then(
                            Commands.argument("bucket", SpawnBucketArgumentType.spawnBucket())
                                .executes { compareNatural(it.source.playerOrException, bucket(it)) }
                        ))
                        .then(Commands.literal("snack").then(
                            Commands.argument("bucket", SpawnBucketArgumentType.spawnBucket())
                                .executes { compareSnack(it.source.playerOrException, bucket(it)) }
                        ))
                )
        )
    }

    private fun bucket(ctx: CommandContext<CommandSourceStack>) = SpawnBucketArgumentType.getSpawnBucket(ctx, "bucket")

    private fun reload(ctx: CommandContext<CommandSourceStack>): Int {
        val error = BitterSnackConfig.load()
        if (error != null) {
            ctx.source.sendFailure(Component.literal("Config error, using defaults: $error"))
            return 0
        }
        val c = BitterSnackConfig.current
        ctx.source.sendSuccess({
            Component.literal("Bitter Snack config reloaded: radius=${c.radius}, durationMinutes=${c.durationMinutes}, " +
                "maxReduction=${c.maxReduction}, affects=${c.affects}, evMode=${c.evMode}")
        }, false)
        return Command.SINGLE_SUCCESS
    }

    private fun info(player: ServerPlayer): Int {
        val level = player.serverLevel()
        val config = BitterSnackConfig.current
        val here = player.blockPosition()
        val nearby = BitterSnackTracker.active(level)
            .map { it to sqrt(it.blockPos.distSqr(here)) }
            .filter { it.second <= config.radius + 64 }
            .sortedBy { it.second }

        player.sendSystemMessage(
            Component.literal("Bitter Snacks near you: ${nearby.size} (area ±${config.radius} blocks, " +
                "cap ÷${BitterDescriptions.formatFactor(config.maxReduction.toFloat())}, affects ${config.affects})")
                .withStyle(ChatFormatting.UNDERLINE)
        )

        for ((snack, distance) in nearby) {
            val inside = BitterSnackDetector.covers(snack.blockPos, here, config.radius)
            val remaining = snack.ticksRemaining(level.gameTime)?.let { formatTicks(it) } ?: "never expires"
            val pos = snack.blockPos
            player.sendSystemMessage(
                Component.literal("${pos.x} ${pos.y} ${pos.z}: ${"%.1f".format(distance)} blocks, ")
                    .append(
                        if (inside) Component.literal("covers you").withStyle(ChatFormatting.GREEN)
                        else Component.literal("out of range").withStyle(ChatFormatting.DARK_GRAY)
                    )
                    .append(Component.literal(", $remaining"))
            )
            val lines = BitterDescriptions.describe(snack.profile(), config.evMode)
            if (lines.isEmpty()) {
                player.sendSystemMessage(Component.literal("  (no reversible seasonings)").withStyle(ChatFormatting.DARK_GRAY))
            }
            lines.forEach { player.sendSystemMessage(Component.literal("  ").append(it)) }
        }
        return Command.SINGLE_SUCCESS
    }

    private fun compareNatural(player: ServerPlayer, bucket: String): Int {
        val config = Cobblemon.config
        val spawner = player.spawner
        val input = SpawningZoneInput(
            cause = SpawnCause(spawner, player),
            world = player.serverLevel(),
            baseX = Mth.ceil(player.x - config.spawningZoneDiameter / 2F),
            baseY = Mth.ceil(player.y - config.spawningZoneHeight / 2F),
            baseZ = Mth.ceil(player.z - config.spawningZoneDiameter / 2F),
            length = config.spawningZoneDiameter,
            height = config.spawningZoneHeight,
            width = config.spawningZoneDiameter
        )
        return compare(player, "Natural spawns at your position", spawner, input, bucket)
    }

    private fun compareSnack(player: ServerPlayer, bucket: String): Int {
        val snack = findNearestPokeSnack(player.serverLevel(), player.blockPosition())
        if (snack == null) {
            player.sendSystemMessage(
                Component.literal("No Poké Snack within $SNACK_SEARCH_RADIUS blocks.").withStyle(ChatFormatting.RED)
            )
            return 0
        }
        val spawner = snack.spawner
        val input = spawner.getZoneInput(SpawnCause(spawner, player))
        val pos = snack.blockPos
        return compare(player, "Poké Snack at ${pos.x} ${pos.y} ${pos.z}", spawner, input, bucket)
    }

    private fun findNearestPokeSnack(level: ServerLevel, from: BlockPos): PokeSnackBlockEntity? {
        val minX = SectionPos.blockToSectionCoord(from.x - SNACK_SEARCH_RADIUS)
        val maxX = SectionPos.blockToSectionCoord(from.x + SNACK_SEARCH_RADIUS)
        val minZ = SectionPos.blockToSectionCoord(from.z - SNACK_SEARCH_RADIUS)
        val maxZ = SectionPos.blockToSectionCoord(from.z + SNACK_SEARCH_RADIUS)
        val maxDistSq = SNACK_SEARCH_RADIUS.toDouble() * SNACK_SEARCH_RADIUS
        var best: PokeSnackBlockEntity? = null
        var bestDist = Double.MAX_VALUE
        for (cx in minX..maxX) for (cz in minZ..maxZ) {
            if (!level.hasChunk(cx, cz)) continue
            for (be in level.getChunk(cx, cz).blockEntities.values) {
                if (be !is PokeSnackBlockEntity || !be.isLure()) continue
                val d = be.blockPos.distSqr(from)
                if (d <= maxDistSq && d < bestDist) {
                    best = be
                    bestDist = d
                }
            }
        }
        return best
    }

    /** Builds the spawn zone twice, the way the spawner itself does, and prints both weight tables. */
    private fun compare(player: ServerPlayer, title: String, spawner: Spawner, rawInput: SpawningZoneInput, bucket: String): Int {
        val input = spawner.constrainArea(rawInput) ?: rawInput
        val before = BitterSnackDetector.withoutBitterSnacks { weightsByName(spawner, input, bucket) }
        val after = weightsByName(spawner, input, bucket)

        val totalBefore = before.values.sum()
        val totalAfter = after.values.sum()

        player.sendSystemMessage(Component.literal("$title, bucket $bucket").withStyle(ChatFormatting.UNDERLINE))
        if (totalBefore <= 0F) {
            player.sendSystemMessage(Component.literal("Nothing can spawn here in that bucket.").withStyle(ChatFormatting.RED))
            return 0
        }

        val names = before.keys.sortedByDescending { before[it] ?: 0F }
        val changed = names.count { (after[it] ?: 0F) != before[it] }
        player.sendSystemMessage(
            Component.literal("$changed of ${names.size} species changed. Format: before% → after% (weight ×factor)")
                .withStyle(ChatFormatting.GRAY)
        )

        // Changed species first, then the rest, up to MAX_LINES.
        val ordered = names.filter { (after[it] ?: 0F) != before[it] } + names.filter { (after[it] ?: 0F) == before[it] }
        for (name in ordered.take(MAX_LINES)) {
            val b = before[name] ?: 0F
            val a = after[name] ?: 0F
            val pb = b / totalBefore * 100F
            val pa = if (totalAfter > 0F) a / totalAfter * 100F else 0F
            val factor = if (b > 0F) a / b else 1F
            val colour = when {
                factor < 0.999F -> ChatFormatting.RED
                pa > pb + 0.005F -> ChatFormatting.GREEN
                else -> ChatFormatting.GRAY
            }
            player.sendSystemMessage(
                Component.literal("$name: ${"%.2f".format(pb)}% → ${"%.2f".format(pa)}% (×${"%.3f".format(factor)})")
                    .withStyle(colour)
            )
        }
        if (ordered.size > MAX_LINES) {
            player.sendSystemMessage(Component.literal("…and ${ordered.size - MAX_LINES} more unchanged.").withStyle(ChatFormatting.DARK_GRAY))
        }
        return Command.SINGLE_SUCCESS
    }

    private fun weightsByName(spawner: Spawner, input: SpawningZoneInput, bucket: String): Map<String, Float> {
        val zone = Cobblemon.spawningZoneGenerator.generate(spawner, input)
        val positions = Cobblemon.areaSpawnablePositionResolver.resolve(spawner, prioritizedAreaCalculators, zone)
        val weights = spawner.selector.getTotalWeights(spawner, bucket, positions)
        val byName = mutableMapOf<String, Float>()
        weights.forEach { (detail, weight) ->
            val name = detail.getName().string
            byName[name] = (byName[name] ?: 0F) + weight
        }
        return byName
    }

    private fun formatTicks(ticks: Long): String {
        val seconds = ticks / 20
        return "%dm %02ds left".format(seconds / 60, seconds % 60)
    }
}
