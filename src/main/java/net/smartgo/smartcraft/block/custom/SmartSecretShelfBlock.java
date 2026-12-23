package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A shelf with a golden book: pull it and the whole column of them gives way for a moment. It never shuts on anybody. */
public class SmartSecretShelfBlock extends Block {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Ticks it stays open. */
    public static final int STAYS = 80;
    private static final int COLUMN = 6;

    public SmartSecretShelfBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(OPEN, false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(OPEN); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return state.getValue(OPEN) ? Shapes.empty() : Shapes.block(); }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(OPEN); }
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(OPEN)) { return InteractionResult.PASS; }
        if (level instanceof ServerLevel server) { open(server, pos); }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    public void open(ServerLevel level, BlockPos pos) {
        BlockPos foot = pos;
        for (int i = 0; i < COLUMN && level.getBlockState(foot.below()).is(this); i++) { foot = foot.below(); }
        for (int i = 0; i < COLUMN && level.getBlockState(foot.above(i)).is(this); i++) { level.setBlock(foot.above(i), defaultBlockState().setValue(OPEN, true), 3); level.scheduleTick(foot.above(i), this, STAYS); }
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1, 0.6F);
        level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.8F, 0.6F);
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(OPEN)) { return; }
        if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.2, 2, 0.2)).isEmpty()) { level.scheduleTick(pos, this, 20); return; }
        level.setBlock(pos, state.setValue(OPEN, false), 3);
        if (!level.getBlockState(pos.below()).is(this)) { level.playSound(null, pos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F); }
    }
}
