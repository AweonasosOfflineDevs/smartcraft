package net.smartgo.smartcraft.block.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Piso 4's ember tile: a floor stone like the others but for hairline cracks with a dull glow in them. Stepping on it
 * without sneaking sets you on fire, with a burst of flames out of the cracks. Walking with care (sneaking) is safe.
 */
public class SapofuerteEmberBlock extends Block {
    /** Seconds on fire for whoever steps on it. */
    public static final int BURN_SECONDS = 5;

    public SapofuerteEmberBlock(Properties properties) { super(properties); }

    @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (entity instanceof Player player && !player.isSteppingCarefully() && !player.isSpectator() && !player.isCreative() && !player.fireImmune()) {
            boolean fresh = player.getRemainingFireTicks() < 20;
            player.setSecondsOnFire(BURN_SECONDS);
            if (fresh && level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.FLAME, pos.getX() + .5, pos.getY() + 1.05, pos.getZ() + .5, 24, .35, .1, .35, .06);
                server.sendParticles(ParticleTypes.LAVA, pos.getX() + .5, pos.getY() + 1.05, pos.getZ() + .5, 4, .3, .05, .3, 0);
                level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 1F, 0.7F);
                level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, .8F, 0.8F);
            }
        }
        super.stepOn(level, pos, state, entity);
    }

    /** The tell: now and then a wisp of smoke from the cracks. */
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(7) != 0 || !level.getBlockState(pos.above()).isAir()) return;
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 1.02, pos.getZ() + random.nextDouble(), 0, 0.015, 0);
    }
}
