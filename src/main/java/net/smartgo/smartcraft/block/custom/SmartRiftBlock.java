package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.dimension.SmartContainment;

/** A piece of the Rift. In the containment (Sector VI of the Smart Monument) it takes whoever touches it somewhere else; anywhere else it only shines. */
public class SmartRiftBlock extends Block {
    public SmartRiftBlock(Properties properties) { super(properties); }
    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level instanceof ServerLevel server && entity instanceof LivingEntity living) { SmartContainment.touched(server, pos, living); }
    }
    @Override public boolean skipRendering(BlockState state, BlockState beside, Direction side) { return beside.is(this) || super.skipRendering(state, beside, side); }
    @Override public float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) { return 1; }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(6) == 0) { level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), random.nextDouble() - .5, random.nextDouble() - .5, random.nextDouble() - .5); }
    }
}
