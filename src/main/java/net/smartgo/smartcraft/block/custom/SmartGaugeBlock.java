package net.smartgo.smartcraft.block.custom;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** One mark of the hangar's pressure gauge (Sector I of the Smart Monument): lit where the needle is, green where it has to be stopped. */
public class SmartGaugeBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT, GOOD = BooleanProperty.create("good");

    public SmartGaugeBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(GOOD, false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LIT, GOOD); }
}
