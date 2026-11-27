package com.bittersnack.component

import com.cobblemon.mod.common.api.fishing.SpawnBait
import com.cobblemon.mod.common.api.fishing.SpawnBaitEffects
import com.mojang.serialization.Codec
import io.netty.buffer.ByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceLocation

/**
 * The same list of bait identifiers Cobblemon's BaitEffectsComponent holds (spawn_bait_effects IDs and
 * `seasonings:<item>` IDs), stored under our own component type.
 *
 * Using Cobblemon's BAIT_EFFECTS directly would make Cobblemon's SeasoningTooltipGenerator describe the
 * Bitter Snack as attracting those Pokémon, so we keep the IDs separate and resolve them the same way.
 */
data class BitterBaitComponent(val effects: List<ResourceLocation>) {
    /** Resolves the IDs through Cobblemon's registry at call time, so datapack and mod seasonings work. */
    fun resolve(): List<SpawnBait.Effect> =
        effects.mapNotNull(SpawnBaitEffects::getFromIdentifier).flatMap { it.effects }

    companion object {
        val CODEC: Codec<BitterBaitComponent> =
            ResourceLocation.CODEC.listOf().xmap(::BitterBaitComponent, BitterBaitComponent::effects)
        val STREAM_CODEC: StreamCodec<ByteBuf, BitterBaitComponent> = ByteBufCodecs.fromCodec(CODEC)
    }
}
