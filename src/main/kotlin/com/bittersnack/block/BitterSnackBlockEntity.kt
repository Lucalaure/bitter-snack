package com.bittersnack.block

import com.bittersnack.component.BitterBaitComponent
import com.bittersnack.config.BitterSnackConfig
import com.bittersnack.registry.BitterSnackRegistry
import com.bittersnack.spawning.BitterProfile
import com.cobblemon.mod.common.CobblemonItemComponents
import com.cobblemon.mod.common.api.cooking.getColourMixFromColors
import com.cobblemon.mod.common.api.fishing.SpawnBait
import com.cobblemon.mod.common.item.components.FoodColourComponent
import com.cobblemon.mod.common.item.components.IngredientComponent
import com.mojang.serialization.Codec
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState

class BitterSnackBlockEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(BitterSnackRegistry.BLOCK_ENTITY, pos, state) {

    companion object {
        const val NEVER_EXPIRES = -1L
        private const val KEY_BITTER_BAIT = "BitterBait"
        private const val KEY_FOOD_COLOUR = "FoodColour"
        private const val KEY_INGREDIENT = "Ingredient"
        private const val KEY_EXPIRES_AT = "ExpiresAt"

        /** Olive green used for an unseasoned snack and mixed into seasoned ones. */
        const val BASE_TINT = 0x7E8F3A

        /** Tint for a snack with the given seasoning colours: Cobblemon's mix, pulled halfway to [BASE_TINT]. */
        fun tintFor(foodColour: FoodColourComponent?): Int {
            val mix = foodColour?.let { getColourMixFromColors(it.getColoursAsARGB()) } ?: return BASE_TINT
            fun channel(shift: Int) = (((mix shr shift) and 0xFF) + ((BASE_TINT shr shift) and 0xFF)) / 2
            return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
    }

    var bitterBait: BitterBaitComponent? = null
    var foodColour: FoodColourComponent? = null
    var ingredient: IngredientComponent? = null

    /** Level game time at which this snack disappears, or [NEVER_EXPIRES]. */
    var expiresAt: Long = NEVER_EXPIRES

    fun initializeFromItemStack(stack: ItemStack, gameTime: Long) {
        bitterBait = stack.get(BitterSnackRegistry.BITTER_BAIT)
        foodColour = stack.get(CobblemonItemComponents.FOOD_COLOUR)
        ingredient = stack.get(CobblemonItemComponents.INGREDIENT)
        val durationTicks = BitterSnackConfig.durationTicks()
        expiresAt = if (durationTicks > 0) gameTime + durationTicks else NEVER_EXPIRES
    }

    fun toItemStack(): ItemStack {
        val stack = ItemStack(BitterSnackRegistry.ITEM)
        bitterBait?.let { stack.set(BitterSnackRegistry.BITTER_BAIT, it) }
        foodColour?.let { stack.set(CobblemonItemComponents.FOOD_COLOUR, it) }
        ingredient?.let { stack.set(CobblemonItemComponents.INGREDIENT, it) }
        return stack
    }

    fun effects(): List<SpawnBait.Effect> = bitterBait?.resolve().orEmpty()

    fun profile(): BitterProfile = BitterProfile.from(effects())

    fun tint(): Int = tintFor(foodColour)

    fun ticksRemaining(gameTime: Long): Long? =
        if (expiresAt == NEVER_EXPIRES) null else (expiresAt - gameTime).coerceAtLeast(0)

    fun isExpired(gameTime: Long) = expiresAt != NEVER_EXPIRES && gameTime >= expiresAt

    fun serverTick(level: Level, pos: BlockPos, state: BlockState) {
        if (level.gameTime % 20L != 0L || !isExpired(level.gameTime)) return
        if (level is ServerLevel) {
            level.sendParticles(ParticleTypes.SMOKE, pos.x + 0.5, pos.y + 0.3, pos.z + 0.5, 12, 0.25, 0.1, 0.25, 0.01)
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.4F)
        // No drop: it has run its course. The block's loot table is empty too.
        level.removeBlock(pos, false)
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)
        bitterBait?.let { put(tag, KEY_BITTER_BAIT, BitterBaitComponent.CODEC, it) }
        foodColour?.let { put(tag, KEY_FOOD_COLOUR, CobblemonItemComponents.FOOD_COLOUR.codec()!!, it) }
        ingredient?.let { put(tag, KEY_INGREDIENT, CobblemonItemComponents.INGREDIENT.codec()!!, it) }
        tag.putLong(KEY_EXPIRES_AT, expiresAt)
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)
        bitterBait = get(tag, KEY_BITTER_BAIT, BitterBaitComponent.CODEC)
        foodColour = get(tag, KEY_FOOD_COLOUR, CobblemonItemComponents.FOOD_COLOUR.codec()!!)
        ingredient = get(tag, KEY_INGREDIENT, CobblemonItemComponents.INGREDIENT.codec()!!)
        expiresAt = if (tag.contains(KEY_EXPIRES_AT)) tag.getLong(KEY_EXPIRES_AT) else NEVER_EXPIRES
    }

    private fun <T> put(tag: CompoundTag, key: String, codec: Codec<T>, value: T) {
        codec.encodeStart(NbtOps.INSTANCE, value).result().ifPresent { tag.put(key, it) }
    }

    private fun <T> get(tag: CompoundTag, key: String, codec: Codec<T>): T? {
        if (!tag.contains(key)) return null
        return codec.parse(NbtOps.INSTANCE, tag.get(key)).result().orElse(null)
    }

    // Synced to clients for the tint and pick-block.
    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag = saveWithoutMetadata(registries)

    override fun getUpdatePacket(): Packet<ClientGamePacketListener> = ClientboundBlockEntityDataPacket.create(this)
}
