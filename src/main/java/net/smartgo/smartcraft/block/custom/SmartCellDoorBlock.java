package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.smartgo.smartcraft.dimension.SmartPrison;
import net.smartgo.smartcraft.entity.ModEntities;

/** A barred door, opened by hand. In the Prison some are OCCUPIED: whoever was inside comes out the first time they open. */
public class SmartCellDoorBlock extends DoorBlock {
    public static final BooleanProperty OCCUPIED = BooleanProperty.create("occupied");
    private static final BlockSetType TYPE = new BlockSetType("smartcraft_cell", true, SoundType.METAL, SoundEvents.IRON_DOOR_CLOSE, SoundEvents.IRON_DOOR_OPEN,
            SoundEvents.IRON_TRAPDOOR_CLOSE, SoundEvents.IRON_TRAPDOOR_OPEN, SoundEvents.METAL_PRESSURE_PLATE_CLICK_OFF, SoundEvents.METAL_PRESSURE_PLATE_CLICK_ON,
            SoundEvents.STONE_BUTTON_CLICK_OFF, SoundEvents.STONE_BUTTON_CLICK_ON);
    public SmartCellDoorBlock(Properties properties) { super(properties, TYPE); registerDefaultState(defaultBlockState().setValue(OCCUPIED, false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { super.createBlockStateDefinition(builder); builder.add(OCCUPIED); }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean occupied = state.getValue(OCCUPIED);
        if (occupied) { state = state.setValue(OCCUPIED, false); level.setBlock(pos, state, 2 | 16); }
        InteractionResult result = super.use(state, level, pos, player, hand, hit);
        if (occupied && level instanceof ServerLevel server) { release(server, state, pos); }
        return result;
    }
    /** The door faces into the cell: they stand two blocks behind it. */
    private static void release(ServerLevel level, BlockState state, BlockPos pos) {
        BlockPos foot = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        BlockPos other = state.getValue(HALF) == DoubleBlockHalf.UPPER ? foot : foot.above();
        BlockState half = level.getBlockState(other);
        if (half.is(state.getBlock())) { level.setBlock(other, half.setValue(OCCUPIED, false), 2 | 16); }
        BlockPos inside = foot.relative(state.getValue(FACING), 2);
        var type = switch (level.random.nextInt(3)) { case 0 -> ModEntities.SMART_ZOMBIE.get(); case 1 -> ModEntities.SMART_SKELETON.get(); default -> ModEntities.SMART_CREEPER.get(); };
        SmartPrison.release(level, type, inside);
        level.playSound(null, inside, SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 1.5F, 0.6F);
    }
}
