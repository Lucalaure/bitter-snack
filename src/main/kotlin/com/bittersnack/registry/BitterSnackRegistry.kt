package com.bittersnack.registry

import com.bittersnack.BitterSnack
import com.bittersnack.block.BitterSnackBlock
import com.bittersnack.block.BitterSnackBlockEntity
import com.bittersnack.component.BitterBaitComponent
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents
import net.minecraft.core.Registry
import net.minecraft.core.component.DataComponentType
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.CreativeModeTabs
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.SoundType
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.material.PushReaction

object BitterSnackRegistry {
    /** Seasoning bait IDs stored on the item. Deliberately not Cobblemon's BAIT_EFFECTS, see [BitterBaitComponent]. */
    val BITTER_BAIT: DataComponentType<BitterBaitComponent> = Registry.register(
        BuiltInRegistries.DATA_COMPONENT_TYPE,
        BitterSnack.id("bitter_bait"),
        DataComponentType.builder<BitterBaitComponent>()
            .persistent(BitterBaitComponent.CODEC)
            .networkSynchronized(BitterBaitComponent.STREAM_CODEC)
            .build()
    )

    val BLOCK: BitterSnackBlock = Registry.register(
        BuiltInRegistries.BLOCK,
        BitterSnack.id("bitter_snack"),
        BitterSnackBlock(
            BlockBehaviour.Properties.of()
                .forceSolidOn()
                .strength(0.5F)
                .sound(SoundType.WOOL)
                .pushReaction(PushReaction.DESTROY)
                .noOcclusion()
        )
    )

    val ITEM: BlockItem = Registry.register(
        BuiltInRegistries.ITEM,
        BitterSnack.id("bitter_snack"),
        BlockItem(BLOCK, Item.Properties().stacksTo(16))
    )

    // build(null) is the standard pattern (Cobblemon does the same): mod block entities have no DataFixer type.
    val BLOCK_ENTITY: BlockEntityType<BitterSnackBlockEntity> = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE,
        BitterSnack.id("bitter_snack"),
        BlockEntityType.Builder.of(::BitterSnackBlockEntity, BLOCK).build(null)
    )

    fun init() {
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register { it.accept(ITEM) }
    }
}
