package com.nyankoro.origamimod;

import com.mojang.serialization.MapCodec;
import com.nyankoro.origamimod.client.ProjectorScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class ProjectorBlock extends Block implements EntityBlock {
    public static final MapCodec<ProjectorBlock> CODEC = simpleCodec(ProjectorBlock::new);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 6, 16);

    public ProjectorBlock(Properties properties) { super(properties); }
    @Override public MapCodec<ProjectorBlock> codec() { return CODEC; }
    @Override public ProjectorEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProjectorEntity(pos, state);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        if (level.isClientSide() && level.getBlockEntity(pos) instanceof ProjectorEntity projector)
            ProjectorScreen.open(projector);
        return InteractionResult.SUCCESS;
    }
}
