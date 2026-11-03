package net.smartgo.smartcraft.block.entity;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.block.custom.RotateBlock;

/** Original player-built structure, exported from New World (2), facing south. */
final class SmartRingTemplate {
    private static final Map<BlockPos, BlockState> BLOCKS = load();

    private static Map<BlockPos, BlockState> load() {
        try (var stream = SmartRingTemplate.class.getResourceAsStream("/data/smartcraft/structures/smartportal.nbt")) {
            if (stream == null) { throw new IOException("Missing smartportal.nbt"); }
            var tag = NbtIo.readCompressed(stream);
            var palette = tag.getList("palette", Tag.TAG_COMPOUND);
            Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
            for (var entry : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                var block = (net.minecraft.nbt.CompoundTag) entry;
                var pos = block.getList("pos", Tag.TAG_INT);
                blocks.put(new BlockPos(6 - pos.getInt(0), pos.getInt(1), 2 - pos.getInt(2)),
                        NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(block.getInt("state"))));
            }
            return blocks;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read the player-built Smart portal", exception);
        }
    }

    static Map<BlockPos, BlockState> blueprint(BlockPos origin, Direction facing, BlockState[] heads) {
        Rotation rotation = switch (facing) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("Horizontal direction required");
        };
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        int head = 0;
        for (var entry : BLOCKS.entrySet()) {
            var pos = entry.getKey();
            BlockState state = entry.getValue().rotate(rotation);
            if (state.is(ModBlocks.SMART.get())) {
                state = heads[head++ % heads.length];
                if (state.hasProperty(RotateBlock.FACING)) { state = state.setValue(RotateBlock.FACING, facing); }
            }
            result.put(SmartRingLayout.at(origin, facing, pos.getX(), pos.getY(), pos.getZ()), state);
        }
        return result;
    }
}
