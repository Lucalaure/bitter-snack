package com.bittersnack.spawning

import com.cobblemon.mod.common.api.fishing.SpawnBait
import com.cobblemon.mod.common.api.fishing.SpawnBait.Effects
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.api.pokemon.egg.EggGroup
import com.cobblemon.mod.common.api.pokemon.stats.Stat
import com.cobblemon.mod.common.api.pokemon.stats.Stats
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail
import com.cobblemon.mod.common.api.types.ElementalType
import com.cobblemon.mod.common.api.types.ElementalTypes
import com.cobblemon.mod.common.pokemon.FormData
import com.cobblemon.mod.common.util.asIdentifierDefaultingNamespace

/**
 * The reversible part of a snack's bait effects, read the same way Cobblemon's SpawnBaitInfluence.affectWeight
 * reads them (Cobblemon 1.8.4):
 *
 * - Typing: only the FIRST `cobblemon:typing` effect counts. Matching species get `1 / value`.
 * - Egg group: the FIRST `cobblemon:egg_group` effect whose group the species has counts. Matching species get `1 / value`.
 * - EV: only the FIRST `cobblemon:ev` effect counts. Cobblemon keeps only species that yield that EV;
 *   we do the opposite and flag species that DO yield it.
 *
 * Effects with `value <= 1` are ignored, since inverting them would boost spawns. Every other effect type
 * (shiny, IVs, nature, bite time, level, rarity bucket and so on) is ignored.
 */
class BitterProfile(
    val typing: TypeEntry?,
    val eggGroups: List<EggGroupEntry>,
    val evStat: Stat?
) {
    data class TypeEntry(val type: ElementalType, val value: Float)
    data class EggGroupEntry(val eggGroup: EggGroup, val value: Float)

    /** What this profile does to one species/form. [factor] multiplies weight; [evExcluded] marks an EV match. */
    data class Result(val factor: Float, val evExcluded: Boolean) {
        val isNeutral get() = factor == 1F && !evExcluded

        companion object {
            val NEUTRAL = Result(1F, false)
        }
    }

    val isEmpty: Boolean get() = typing == null && eggGroups.isEmpty() && evStat == null

    fun evaluate(form: FormData): Result {
        val evExcluded = evStat != null && (form.evYield[evStat] ?: 0) > 0

        var factor = 1F
        if (typing != null && form.types.contains(typing.type)) {
            factor /= typing.value
        }

        // Mirror Cobblemon: the first egg group effect that matches is the only one applied.
        val eggMatch = eggGroups.firstOrNull { form.eggGroups.contains(it.eggGroup) }
        if (eggMatch != null) {
            factor /= eggMatch.value
        }

        return Result(factor, evExcluded)
    }

    companion object {
        val EMPTY = BitterProfile(null, emptyList(), null)

        fun from(effects: List<SpawnBait.Effect>): BitterProfile {
            if (effects.isEmpty()) return EMPTY

            // Cobblemon uses effects.firstOrNull { TYPING }; if that one is unusable, no typing applies.
            val typingEffect = effects.firstOrNull { it.type == Effects.TYPING }
            val typing = typingEffect?.let { effect ->
                val type = effect.subcategory?.path?.let { ElementalTypes.get(it) }
                if (type != null && effect.value > 1.0) TypeEntry(type, effect.value.toFloat()) else null
            }

            // Order is kept because Cobblemon picks the first matching entry per species.
            // Entries with value <= 1 stay in the list (as 1.0, a no-op) so they still "win" first-match like in Cobblemon.
            val eggGroups = effects
                .filter { it.type == Effects.EGG_GROUP }
                .mapNotNull { effect ->
                    val group = effect.subcategory?.path?.let { EggGroup.fromIdentifier(it) } ?: return@mapNotNull null
                    EggGroupEntry(group, if (effect.value > 1.0) effect.value.toFloat() else 1F)
                }
                .let { entries -> if (entries.all { it.value == 1F }) emptyList() else entries }

            val evStat = effects.firstOrNull { it.type == Effects.EV }
                ?.subcategory?.path
                ?.let { Stats.getStat(it) }

            return BitterProfile(typing, eggGroups, evStat)
        }

        /** Resolves the species form exactly as SpawnBaitInfluence does. Herds and non-Pokémon details give null. */
        fun formOf(detail: SpawnDetail): FormData? {
            val pokemonDetail = detail as? PokemonSpawnDetail ?: return null
            val species = pokemonDetail.pokemon.species
                ?.let { PokemonSpecies.getByIdentifier(it.asIdentifierDefaultingNamespace()) }
                ?: return null
            return species.getForm(pokemonDetail.pokemon.aspects)
        }
    }
}
