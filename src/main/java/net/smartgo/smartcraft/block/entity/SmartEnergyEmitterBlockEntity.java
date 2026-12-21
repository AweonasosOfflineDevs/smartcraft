package net.smartgo.smartcraft.block.entity;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.smartgo.smartcraft.worldgen.SmartFracturedIslands;
import net.smartgo.smartcraft.worldgen.SmartIslandEnergy;

/** One passive controller per special island. Parameters travel in the standard chunk BE packet. */
public final class SmartEnergyEmitterBlockEntity extends BlockEntity {
    private SmartFracturedIslands.Island island;
    private boolean test;
    private List<SmartIslandEnergy.Ray> rays = List.of();
    private AABB bounds;

    public SmartEnergyEmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SMART_ENERGY_EMITTER.get(), pos, state);
        bounds = new AABB(pos);
    }
    public void configure(SmartFracturedIslands.Island island, boolean test) {
        this.island = island; this.test = test;
        rebuild(); setChanged();
    }
    /** Protochunks already track this newly placed BE; avoid FULL-chunk updates during decoration. */
    public void configureForGeneration(SmartFracturedIslands.Island island) {
        this.island = island; this.test = false; rebuild();
    }
    private void rebuild() {
        rays = island == null ? List.of() : SmartIslandEnergy.layout(island, worldPosition, test);
        bounds = SmartIslandEnergy.bounds(worldPosition, rays);
    }
    public List<SmartIslandEnergy.Ray> rays() { return rays; }
    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (island == null) { return; }
        CompoundTag data = new CompoundTag();
        data.putInt("X", island.center().getX() - worldPosition.getX());
        data.putInt("Y", island.center().getY() - worldPosition.getY());
        data.putInt("Z", island.center().getZ() - worldPosition.getZ());
        data.putInt("Radius", island.radius()); data.putInt("Thickness", island.thickness());
        data.putInt("Rotation", island.rotation()); data.putInt("Sides", island.sides());
        data.putBoolean("Ruins", island.ruins()); data.putBoolean("Energy", island.energy());
        data.putLong("Seed", island.seed()); data.putBoolean("Test", test);
        tag.put("IslandEnergy", data);
    }
    @Override public void load(CompoundTag tag) {
        super.load(tag); island = null; test = false;
        if (tag.contains("IslandEnergy", 10)) {
            var data = tag.getCompound("IslandEnergy");
            island = new SmartFracturedIslands.Island(worldPosition.offset(Mth.clamp(data.getInt("X"), -16, 16),
                    Mth.clamp(data.getInt("Y"), -16, 16), Mth.clamp(data.getInt("Z"), -16, 16)),
                    Mth.clamp(data.getInt("Radius"), 6, 20), Mth.clamp(data.getInt("Thickness"), 5, 15),
                    Math.floorMod(data.getInt("Rotation"), 4), Mth.clamp(data.getInt("Sides"), 5, 8),
                    data.getBoolean("Ruins"), data.getBoolean("Energy"), data.getLong("Seed"));
            test = data.getBoolean("Test");
        }
        rebuild();
    }
    @Override public AABB getRenderBoundingBox() { return bounds; }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
