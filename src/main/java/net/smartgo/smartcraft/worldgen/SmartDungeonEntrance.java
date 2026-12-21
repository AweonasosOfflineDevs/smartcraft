package net.smartgo.smartcraft.worldgen;

import java.io.IOException;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Player-built entrance. Coordinates are relative to the bottom stair's central pillar. */
public final class SmartDungeonEntrance {
    public record Connection(BlockPos feet, Direction outward) {}
    private static final Map<BlockPos, BlockState> ORIGINAL = load();
    public static Map<BlockPos, BlockState> original() { return ORIGINAL; }
    public static Connection connection() {
        // Detect the lowest stair and the outward radial direction, rather than the surface facing.
        var lowest = ORIGINAL.entrySet().stream().filter(e -> e.getValue().getBlock() instanceof StairBlock)
                .min(Comparator.comparingInt(e -> e.getKey().getY())).orElseThrow();
        BlockPos p = lowest.getKey();
        Direction outward = Math.abs(p.getX()) > Math.abs(p.getZ())
                ? (p.getX() > 0 ? Direction.EAST : Direction.WEST)
                : (p.getZ() > 0 ? Direction.SOUTH : Direction.NORTH);
        // Spiral descends onto the clockwise tangential landing, south of the saved lower stair.
        Direction exit = outward.getClockWise();
        return new Connection(new BlockPos(exit.getStepX() * 5, 0, exit.getStepZ() * 5), exit);
    }
    private static Map<BlockPos, BlockState> load() {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (int part = 1; part <= 2; part++) {
            try (var stream = SmartDungeonEntrance.class.getResourceAsStream("/data/smartcraft/structures/dungeon" + part + ".nbt")) {
                if (stream == null) { throw new IOException("Missing player dungeon entrance"); }
                var tag = NbtIo.readCompressed(stream);
                var size = tag.getList("size", Tag.TAG_INT);
                if (size.getInt(0) != 9 || size.getInt(2) != 9 || size.getInt(1) != (part == 1 ? 33 : 19)) {
                    throw new IOException("Entrance dimensions changed; revalidate the spiral connection");
                }
                var palette = tag.getList("palette", Tag.TAG_COMPOUND);
                for (var element : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                    var block = (CompoundTag) element;
                    var p = block.getList("pos", Tag.TAG_INT);
                    var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(block.getInt("state")));
                    if (!state.is(Blocks.STRUCTURE_VOID)) {
                        result.put(new BlockPos(p.getInt(0) - 4, p.getInt(1) + (part == 1 ? 0 : 33), p.getInt(2) - 4), state);
                    }
                }
            } catch (IOException error) { throw new IllegalStateException("Cannot read saved dungeon entrance", error); }
        }
        return Collections.unmodifiableMap(result);
    }
}
