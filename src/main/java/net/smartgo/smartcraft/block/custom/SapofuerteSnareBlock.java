package net.smartgo.smartcraft.block.custom;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;

/**
 * Piso 4's web snare: silk drawn flat on the floor, like a stain more than a cobweb. Whoever steps on it is caught
 * (they can barely move or jump) until they break it, which is quick. A broken snare is only dormant: an invisible,
 * empty state that weaves itself back after a while.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public class SapofuerteSnareBlock extends Block {
    public static final BooleanProperty ARMED = BooleanProperty.create("armed");
    private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 1, 16);
    /** Seconds the silk takes to grow back, at random in between. */
    public static final int REGROW_MIN = 25 * 20, REGROW_MAX = 50 * 20;
    /** How much of their movement is left while caught. */
    public static final Vec3 HOLD = new Vec3(0.04, 0.02, 0.04);
    private static final Map<UUID, Long> WARNED = new ConcurrentHashMap<>();
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { WARNED.clear(); }

    public SapofuerteSnareBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ARMED, true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(ARMED); }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(ARMED) ? FLAT : Shapes.empty();
    }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return Shapes.empty(); }
    @Override public RenderShape getRenderShape(BlockState state) { return state.getValue(ARMED) ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Override public boolean canBeReplaced(BlockState state, BlockPlaceContext context) { return !state.getValue(ARMED); }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!state.getValue(ARMED) || !(entity instanceof Player player) || player.isSpectator() || player.getAbilities().flying) return;
        if (entity.getY() > pos.getY() + 0.2) return; // only underfoot
        entity.makeStuckInBlock(state, HOLD);
        if (level.isClientSide) return;
        long now = level.getGameTime();
        Long last = WARNED.get(player.getUUID());
        if (last == null || now - last > 40) {
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1F, 0.5F);
            level.playSound(null, pos, SoundEvents.SPIDER_STEP, SoundSource.HOSTILE, 1F, 0.6F);
            player.displayClientMessage(Component.literal("¡La seda te atrapó! Rómpela para soltarte").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        WARNED.put(player.getUUID(), now);
        if (WARNED.size() > 64) WARNED.values().removeIf(t -> now - t > 40);
    }

    /** Breaking it in survival only puts it to sleep; it weaves itself back later. */
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (player.isCreative() || !state.getValue(ARMED)) return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        playerWillDestroy(level, pos, state, player);
        level.setBlock(pos, state.setValue(ARMED, false), Block.UPDATE_ALL);
        level.scheduleTick(pos, this, REGROW_MIN + level.random.nextInt(REGROW_MAX - REGROW_MIN + 1));
        return true;
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(ARMED)) return;
        // Not under somebody's feet: it waits until the spot is clear.
        if (!level.getEntitiesOfClass(Player.class, new AABB(pos)).isEmpty()) { level.scheduleTick(pos, this, 40); return; }
        level.setBlock(pos, state.setValue(ARMED, true), Block.UPDATE_ALL);
    }
}
