package com.nyankoro.origamimod;

import com.mojang.serialization.MapCodec;
import com.nyankoro.origamimod.client.OrigamiEditorScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class OrigamiWorkbenchBlock extends Block {
    public static final MapCodec<OrigamiWorkbenchBlock> CODEC = simpleCodec(OrigamiWorkbenchBlock::new);

    public OrigamiWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<OrigamiWorkbenchBlock> codec() {
        return CODEC;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            OrigamiEditorScreen.openWorkbench();
        }
        return InteractionResult.SUCCESS;
    }
}
