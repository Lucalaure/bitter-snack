package com.bittersnack.spawning

import com.bittersnack.config.EvMode
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

/** Text lines describing a [BitterProfile], shared by the item tooltip and `/bittersnack info`. */
object BitterDescriptions {
    fun formatFactor(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else "%.2f".format(value)

    fun describe(profile: BitterProfile, evMode: EvMode?): List<MutableComponent> {
        val lines = mutableListOf<MutableComponent>()

        profile.typing?.let { entry ->
            lines += Component.translatable(
                "bittersnack.tooltip.type",
                entry.type.displayName.copy().withStyle(ChatFormatting.WHITE),
                formatFactor(entry.value)
            ).withStyle(ChatFormatting.GRAY)
        }

        profile.eggGroups.filter { it.value > 1F }.forEach { entry ->
            lines += Component.translatable(
                "bittersnack.tooltip.egg_group",
                Component.translatable("cobblemon.egg_group.${entry.eggGroup.name.lowercase()}").withStyle(ChatFormatting.WHITE),
                formatFactor(entry.value)
            ).withStyle(ChatFormatting.GRAY)
        }

        profile.evStat?.let { stat ->
            val key = when (evMode) {
                EvMode.CAPPED -> "bittersnack.tooltip.ev.capped"
                EvMode.REMOVE -> "bittersnack.tooltip.ev.remove"
                null -> "bittersnack.tooltip.ev"
            }
            lines += Component.translatable(key, stat.displayName.copy().withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY)
        }

        return lines
    }
}
