package net.smartgo.smartcraft.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.SmartPortalBlock;
import net.smartgo.smartcraft.block.custom.SmartizadorBlock;
import net.smartgo.smartcraft.block.custom.RotateBlock;
import net.smartgo.smartcraft.block.entity.SmartRitual;
import net.smartgo.smartcraft.block.entity.SmartizadorBlockEntity;
import net.smartgo.smartcraft.block.entity.SmartRitualWeather;
import net.smartgo.smartcraft.block.entity.SmartRingLayout;
import net.smartgo.smartcraft.block.entity.SmartRingStructure;
import net.smartgo.smartcraft.item.ModItems;

@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public class SmartRitualGameTests {
    private static SmartizadorBlockEntity setup(GameTestHelper helper, Direction facing) {
        for (int x = 0; x < 15; x++) {
            for (int y = 0; y < 11; y++) {
                for (int z = 0; z < 15; z++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); }
            }
        }
        BlockPos center = new BlockPos(7, 1, 7);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.setBlock(center.offset(x, -1, z), Math.abs(x) == 1 && Math.abs(z) == 1
                        ? ModBlocks.SMARTGO.get() : ModBlocks.SMARTGORITA_BLOCK.get());
            }
        }
        helper.setBlock(center, ModBlocks.SMARTIZADOR.get().defaultBlockState().setValue(SmartizadorBlock.FACING, facing));
        return (SmartizadorBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(center));
    }

    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockSurvivalPlayer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.UNSTABLE_SMARTCORE.get()));
        return player;
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 540)
    public static void ritualCompletesAndPreservesMachine(GameTestHelper helper) {
        SmartizadorBlockEntity machine = setup(helper, Direction.NORTH);
        BlockPos groundOrigin = SmartRingLayout.originFromMachine(machine.getBlockPos(), Direction.NORTH);
        for (int x = -11; x <= 11; x++) {
            for (int z = -8; z <= 8; z++) {
                helper.getLevel().setBlock(groundOrigin.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 3);
            }
        }
        BlockPos occupied = SmartRingLayout.at(groundOrigin, Direction.NORTH, 0, 3, 0);
        helper.getLevel().setBlock(occupied, Blocks.CHEST.defaultBlockState(), 3);
        machine.inventory.setStackInSlot(0, new ItemStack(ModBlocks.SMART.get(), 12));
        Player player = player(helper);
        helper.assertTrue(machine.startRitual(player, InteractionHand.MAIN_HAND), "Complete base must start ritual");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Starting must consume exactly one unstable core");
        helper.assertTrue(!machine.startRitual(player, InteractionHand.MAIN_HAND), "Active ritual must not restart");
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(helper.getLevel().getBlockState(SmartRitual.corner(machine.getBlockPos(), i)).isAir(), "Heads must leave their corners");
        }
        // Simulate the block entity being saved and reloaded midway through the ritual.
        CompoundTag saved = machine.saveWithoutMetadata();
        machine.load(saved);
        helper.assertTrue(machine.isRitualActive(), "Ritual must survive reloading its saved state");
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(machine.isRitualActive(), "Long ritual must remain active during ascent");
            helper.assertTrue(!helper.getLevel().isRaining() && !helper.getLevel().isThundering(), "Ritual must stay rain-free");
        });
        helper.runAfterDelay(SmartRitual.DURATION + 10, () -> {
            BlockPos origin = SmartRingLayout.originFromMachine(machine.getBlockPos(), Direction.NORTH);
            helper.assertTrue(!machine.isRitualActive(), "Ritual must finish");
            helper.assertTrue(helper.getLevel().getBlockState(groundOrigin.below()).is(ModBlocks.SMART_CRUST.get()),
                    "Ritual must contaminate the soil beneath its platform: " + groundOrigin + "; ground="
                            + helper.getLevel().getBlockState(groundOrigin.below()) + "; above="
                            + helper.getLevel().getBlockState(groundOrigin) + ", "
                            + helper.getLevel().getBlockState(groundOrigin.above()) + ", "
                            + helper.getLevel().getBlockState(groundOrigin.above(2)));
            int contaminated = 0, unchanged = 0;
            for (int x = -11; x <= 11; x++) {
                for (int z = -8; z <= 8; z++) {
                    var soil = helper.getLevel().getBlockState(groundOrigin.offset(x, -1, z));
                    if (soil.is(ModBlocks.SMART_CRUST.get())) { contaminated++; }
                    if (soil.is(Blocks.DIRT)) { unchanged++; }
                }
            }
            helper.assertTrue(contaminated > 30 && unchanged > 30, "Contamination must form a partial patch, not a rectangle");
            helper.assertTrue(!helper.getLevel().isRaining() && !helper.getLevel().isThundering(), "Completed ritual must leave clear weather");
            helper.assertTrue(!machine.getBlockState().getValue(SmartizadorBlock.RITUAL), "Machine model must return");
            helper.assertTrue(machine.inventory.getStackInSlot(0).getCount() == 12, "Ritual must preserve machine inventory");
            helper.assertTrue(SmartRingLayout.machinePosition(origin, Direction.NORTH).equals(machine.getBlockPos()), "Original machine must become the front machine at (0,1,-1)");
            helper.assertTrue(helper.getLevel().getBlockState(machine.getBlockPos().below()).is(Blocks.POLISHED_DEEPSLATE), "Saved polished deepslate base must replace the ritual pedestal");
            helper.assertTrue(helper.getLevel().getBlockState(SmartRingLayout.at(origin, Direction.NORTH, 0, 3, 0)).is(ModBlocks.SMART_PORTAL.get()), "Portal must appear");
            helper.assertTrue(helper.getLevel().getBlockState(SmartRingLayout.at(origin, Direction.NORTH, 0, 3, 0)).getValue(SmartPortalBlock.AXIS) == Direction.Axis.X, "Portal must face the machine direction");
            int heads = 0;
            int stairs = 0;
            for (int y = 0; y <= 9; y++) {
                for (int x = -6; x <= 6; x++) {
                    for (int depth = -1; depth <= 1; depth++) {
                        var state = helper.getLevel().getBlockState(SmartRingLayout.at(origin, Direction.NORTH, x, y, depth));
                        if (state.is(SmartRitual.HEADS)) {
                            heads++;
                            helper.assertTrue(state.getValue(RotateBlock.FACING) == Direction.NORTH, "All seven heads must face forward");
                        }
                        if (state.getBlock() instanceof net.minecraft.world.level.block.StairBlock) { stairs++; }
                    }
                }
            }
            helper.assertTrue(heads == 7, "Circular frame must have exactly seven Smart heads");
            helper.assertTrue(stairs > 10, "Frame and dais must contain dark stone stairs");
            helper.assertTrue(helper.getLevel().getBlockState(SmartRingLayout.at(origin, Direction.NORTH, 0, 9, -1)).is(ModBlocks.SMARTGO.get()), "Seventh head must crown the front ring");
            helper.getLevel().destroyBlock(SmartRingLayout.at(origin, Direction.NORTH, 0, 9, -1), false);
            helper.runAfterDelay(25, () -> {
                helper.assertTrue(!helper.getLevel().getBlockState(SmartRingLayout.at(origin, Direction.NORTH, 0, 3, 0)).is(ModBlocks.SMART_PORTAL.get()), "Breaking the ring must close the decorative portal");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 40)
    public static void invalidBaseRejectsButObstructionsAllowRitual(GameTestHelper helper) {
        SmartizadorBlockEntity machine = setup(helper, Direction.EAST);
        Player player = player(helper);
        BlockPos corner = SmartRitual.corner(machine.getBlockPos(), 0);
        helper.getLevel().setBlock(corner, Blocks.STONE.defaultBlockState(), 3);
        helper.assertTrue(!machine.startRitual(player, InteractionHand.MAIN_HAND), "Wrong corner must reject ritual");
        helper.assertTrue(player.getMainHandItem().is(ModItems.UNSTABLE_SMARTCORE.get()), "Invalid base must keep core");
        helper.getLevel().setBlock(corner, ModBlocks.SMART.get().defaultBlockState(), 3);
        BlockPos origin = SmartRingLayout.originFromMachine(machine.getBlockPos(), Direction.EAST);
        BlockPos obstruction = SmartRingLayout.at(origin, Direction.EAST, 0, 3, 0);
        helper.getLevel().setBlock(obstruction, Blocks.CHEST.defaultBlockState(), 3);
        BlockPos frontCrown = SmartRingLayout.at(origin, Direction.EAST, -6, 0, 1);
        helper.getLevel().setBlock(frontCrown, Blocks.CHEST.defaultBlockState(), 3);
        helper.assertTrue(machine.startRitual(player, InteractionHand.MAIN_HAND), "Occupied ring and aperture must allow ritual");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Accepted ritual must consume core");
        machine.abortRitual();
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", timeoutTicks = 40)
    public static void interruptedRitualRestoresHeadsAndRefundsOnce(GameTestHelper helper) {
        SmartizadorBlockEntity machine = setup(helper, Direction.EAST);
        // Earlier ritual tests may have left refunded cores at this grid spot: count only this abort.
        helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(3),
                entity -> entity.getItem().is(ModItems.UNSTABLE_SMARTCORE.get())).forEach(net.minecraft.world.entity.Entity::discard);
        Player player = player(helper);
        helper.assertTrue(machine.startRitual(player, InteractionHand.MAIN_HAND), "East-facing ritual must start");
        BlockPos origin = SmartRingLayout.originFromMachine(machine.getBlockPos(), Direction.EAST);
        BlockPos obstruction = SmartRingLayout.at(origin, Direction.EAST, 0, 3, 0);
        helper.getLevel().setBlock(obstruction, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        machine.tickRitual();
        helper.assertTrue(machine.isRitualActive(), "New obstructions must not interrupt ritual");
        helper.getLevel().setBlock(machine.getBlockPos().below(), Blocks.STONE.defaultBlockState(), 3);
        machine.tickRitual();
        helper.assertTrue(!machine.isRitualActive(), "Breaking the ritual base must still abort");
        for (int i = 0; i < 4; i++) {
            helper.assertTrue(helper.getLevel().getBlockState(SmartRitual.corner(machine.getBlockPos(), i)).is(ModBlocks.SMARTGO.get()), "Aborted ritual must restore heads");
        }
        machine.abortRitual();
        var drops = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(machine.getBlockPos()).inflate(2), entity -> entity.getItem().is(ModItems.UNSTABLE_SMARTCORE.get()));
        helper.assertTrue(drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "Abort must refund exactly one core");
        helper.assertTrue(helper.getLevel().getBlockState(obstruction).is(Blocks.GOLD_BLOCK), "Abort must preserve the obstruction");
        helper.succeed();
    }

    @GameTest(template = "test/ritual_empty", batch = "ritual_weather", timeoutTicks = 100)
    public static void sharedDryWeatherSurvivesOneReleaseAndExpiresWhenUnloaded(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos first = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos second = helper.absolutePos(new BlockPos(6, 1, 6));
        level.setWeatherParameters(0, 1000, true, true);
        level.setRainLevel(1);
        level.setThunderLevel(1);
        SmartRitualWeather.maintain(level, first);
        SmartRitualWeather.maintain(level, second);
        SmartRitualWeather.release(level, first);
        helper.assertTrue(!level.getLevelData().isRaining() && level.getRainLevel(1) == 0
                && level.getThunderLevel(1) == 0, "Ritual must immediately clear existing rain and thunder");
        var data = level.getDataStorage().get(SmartRitualWeather::load, "smartcraft_ritual_weather");
        CompoundTag saved = data.save(new CompoundTag());
        CompoundTag restored = SmartRitualWeather.load(saved).save(new CompoundTag());
        helper.assertTrue(restored.getLongArray("Rituals").length == 2 && restored.getBoolean("Controlling"), "Weather ownership must survive saving");
        // No further heartbeats: simulate the remaining machine's chunk unloading.
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(!level.getLevelData().isRaining() && !level.isThundering(), "Unloaded machines must not leave stuck storms");
            helper.assertTrue(level.getRainLevel(1) == 0 && level.getThunderLevel(1) == 0, "Expired ritual weather must be completely clear");
            helper.succeed();
        });
    }

    @GameTest(template = "test/ritual_empty", batch = "ring_layout", timeoutTicks = 40)
    public static void exactLayoutRotatesWithEmptyThenPassableInterior(GameTestHelper helper) {
        for (Direction facing : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            for (int x = 0; x < 15; x++) {
                for (int y = 0; y < 11; y++) {
                    for (int z = 0; z < 15; z++) { helper.setBlock(new BlockPos(x, y, z), Blocks.AIR); }
                }
            }
            BlockPos origin = helper.absolutePos(new BlockPos(7, 0, 7));
            SmartRingStructure structure = new SmartRingStructure(helper.getLevel());
            structure.generate(origin, facing);
            helper.assertTrue(structure.isIntact(origin, facing), "Generated matrix must validate in every direction");
            int heads = 0;
            int crystals = 0, lanterns = 0;
            var plan = SmartRingStructure.blueprint(origin, facing, new net.minecraft.world.level.block.state.BlockState[]{ModBlocks.SMART.get().defaultBlockState()});
            for (var entry : plan.entrySet()) {
                var actual = helper.getLevel().getBlockState(entry.getKey());
                if (entry.getValue().is(SmartRitual.HEADS)) {
                    heads++;
                    helper.assertTrue(actual.is(SmartRitual.HEADS) && actual.getValue(RotateBlock.FACING) == facing, "Saved heads must rotate with the structure");
                }
                if (actual.is(ModBlocks.SMART_CRYSTAL.get())) { crystals++; }
                if (actual.is(Blocks.LANTERN)) { lanterns++; }
            }
            helper.assertTrue(heads == 7 && crystals > 0 && lanterns > 0, "Saved structure must preserve heads, crystals and lanterns");
            helper.assertTrue(plan.size() == 936, "Complete saved 13x12x6 structure must be imported");
            BlockPos machinePos = SmartRingLayout.machinePosition(origin, facing);
            var machine = (SmartizadorBlockEntity) helper.getLevel().getBlockEntity(machinePos);
            Player player = player(helper);
            helper.assertTrue(machine.startRitual(player, InteractionHand.MAIN_HAND), "Overcharging a prepared ring must activate its aperture");
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Prepared activation must consume its core");
            int filmCells = 0;
            for (int y = 1; y <= 9; y++) {
                for (int x = -5; x <= 5; x++) {
                    if (SmartRingLayout.portalInterior(x, y)) {
                        filmCells++;
                        BlockPos pos = SmartRingLayout.at(origin, facing, x, y, 0);
                        var state = helper.getLevel().getBlockState(pos);
                        helper.assertTrue(state.is(ModBlocks.SMART_PORTAL.get()) && state.getCollisionShape(helper.getLevel(), pos).isEmpty(), "Every portal cell must be traversable");
                    }
                    helper.assertTrue(!helper.getLevel().getBlockState(SmartRingLayout.at(origin, facing, x, y, -1)).is(ModBlocks.SMART_PORTAL.get())
                            && !helper.getLevel().getBlockState(SmartRingLayout.at(origin, facing, x, y, 1)).is(ModBlocks.SMART_PORTAL.get()), "Portal film must stay strictly between front and back walls");
                }
            }
            helper.assertTrue(filmCells == 56, "Middle film must be larger than the original 31-cell aperture");
            helper.assertTrue(structure.isIntact(origin, facing), "Three-layer frame must validate after activation");
            structure.deactivate(origin, facing);
        }
        helper.succeed();
    }
}
