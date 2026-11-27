package com.bittersnack.block

import com.bittersnack.registry.BitterSnackRegistry
import com.mojang.serialization.MapCodec
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

/**
 * A Poké Snack-shaped block that nothing eats. It has no bites; it simply expires (see [BitterSnackBlockEntity]).
 */
class BitterSnackBlock(properties: Properties) : BaseEntityBlock(properties) {
    companion object {
        val FACING = HorizontalDirectionalBlock.FACING
        val CODEC: MapCodec<BitterSnackBlock> = simpleCodec(::BitterSnackBlock)

        // Same footprint and height as an uneaten Poké Snack (PokeSnackBlock.SOUTH_SHAPES[0]).
        private val SHAPE: VoxelShape = Shapes.box(0.0625, 0.0, 0.0625, 0.9375, 0.4375, 0.9375)
    }

    init {
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH))
    }

    override fun codec(): MapCodec<out BaseEntityBlock> = CODEC

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING)
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = BitterSnackBlockEntity(pos, state)

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) = SHAPE

    override fun getRenderShape(state: BlockState) = RenderShape.MODEL

    override fun getStateForPlacement(ctx: BlockPlaceContext): BlockState? {
        val state = defaultBlockState().setValue(FACING, ctx.horizontalDirection.opposite)
        return if (state.canSurvive(ctx.level, ctx.clickedPos)) state else null
    }

    // Same rule as vanilla cake.
    @Suppress("DEPRECATION")
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean =
        level.getBlockState(pos.below()).isSolid

    override fun updateShape(
        state: BlockState,
        direction: Direction,
        neighborState: BlockState,
        level: LevelAccessor,
        pos: BlockPos,
        neighborPos: BlockPos
    ): BlockState {
        if (direction == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState()
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos)
    }

    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: LivingEntity?, stack: ItemStack) {
        super.setPlacedBy(level, pos, state, placer, stack)
        val blockEntity = level.getBlockEntity(pos) as? BitterSnackBlockEntity ?: return
        blockEntity.initializeFromItemStack(stack, level.gameTime)
        blockEntity.setChanged()
        level.sendBlockUpdated(pos, state, state, UPDATE_CLIENTS)
    }

    override fun getCloneItemStack(level: LevelReader, pos: BlockPos, state: BlockState): ItemStack {
        val blockEntity = level.getBlockEntity(pos) as? BitterSnackBlockEntity ?: return ItemStack(this)
        return blockEntity.toItemStack()
    }

    override fun <T : BlockEntity> getTicker(
        level: Level,
        state: BlockState,
        type: BlockEntityType<T>
    ): BlockEntityTicker<T>? {
        if (level.isClientSide) return null
        return createTickerHelper(type, BitterSnackRegistry.BLOCK_ENTITY) { tickLevel, tickPos, tickState, blockEntity ->
            blockEntity.serverTick(tickLevel, tickPos, tickState)
        }
    }

    override fun animateTick(state: BlockState, level: Level, pos: BlockPos, random: RandomSource) {
        if (random.nextInt(6) == 0) {
            level.addParticle(
                ParticleTypes.SMOKE,
                pos.x + 0.25 + random.nextDouble() * 0.5,
                pos.y + 0.5,
                pos.z + 0.25 + random.nextDouble() * 0.5,
                0.0, 0.02, 0.0
            )
        }
    }
}
