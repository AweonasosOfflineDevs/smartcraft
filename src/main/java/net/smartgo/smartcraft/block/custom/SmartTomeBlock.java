package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.smartgo.smartcraft.dimension.SmartArchive;

/** A tome on its stand. The four of the Archive (Sector VII of the Smart Monument) belong to the Great Book; any other just opens and closes. */
public class SmartTomeBlock extends Block {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    public SmartTomeBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(OPEN, false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(OPEN); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            int index = SmartArchive.tome(server, pos);
            if (index < 0) { SmartArchive.turn(server, pos, !state.getValue(OPEN)); }
            else if (state.getValue(OPEN)) { SmartArchive.CIRCUITS.tell(server, player); }
            else { SmartArchive.touch(server, index, player); }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(OPEN) || random.nextInt(3) == 0) { level.addParticle(ParticleTypes.ENCHANT, pos.getX() + .5, pos.getY() + 1.6, pos.getZ() + .5, (random.nextDouble() - .5) * 2, random.nextDouble() - .8, (random.nextDouble() - .5) * 2); }
    }
}
