package com.bittersnack.spawning

import com.bittersnack.block.BitterSnackBlockEntity
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps track of the Bitter Snacks loaded in each level, so spawn zone generation doesn't have to scan blocks.
 * Uses Fabric's block entity load/unload events (unload also fires when the block is removed).
 */
object BitterSnackTracker {
    private val byLevel = ConcurrentHashMap<ResourceKey<Level>, MutableSet<BitterSnackBlockEntity>>()

    fun init() {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register { blockEntity, level ->
            if (blockEntity is BitterSnackBlockEntity) setFor(level).add(blockEntity)
        }
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { blockEntity, level ->
            if (blockEntity is BitterSnackBlockEntity) byLevel[level.dimension()]?.remove(blockEntity)
        }
        ServerLifecycleEvents.SERVER_STOPPED.register { byLevel.clear() }
    }

    private fun setFor(level: ServerLevel) = byLevel.computeIfAbsent(level.dimension()) { ConcurrentHashMap.newKeySet() }

    /** Active (not removed, not expired) snacks in [level]. */
    fun active(level: ServerLevel): List<BitterSnackBlockEntity> {
        val set = byLevel[level.dimension()] ?: return emptyList()
        set.removeIf { it.isRemoved }
        val now = level.gameTime
        return set.filter { !it.isExpired(now) }
    }
}
