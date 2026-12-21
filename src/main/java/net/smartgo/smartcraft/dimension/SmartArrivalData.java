package net.smartgo.smartcraft.dimension;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class SmartArrivalData extends SavedData {
    private BlockPos origin;
    private int groundVersion;
    private long[] carving = new long[0];
    private long[] surfaces = new long[0];
    private int progress;
    private boolean preparing;
    private CompoundTag inventory = new CompoundTag();
    public static SmartArrivalData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(SmartArrivalData::load, SmartArrivalData::new, "smartcraft_arrival");
    }
    public static SmartArrivalData load(CompoundTag tag) {
        SmartArrivalData data = new SmartArrivalData();
        if (tag.contains("Origin")) { data.origin = BlockPos.of(tag.getLong("Origin")); }
        data.groundVersion = tag.getInt("GroundVersion");
        data.carving = tag.getLongArray("Carving");
        data.surfaces = tag.getLongArray("Surfaces");
        data.progress = Math.max(0, Math.min(tag.getInt("Progress"), data.carving.length));
        data.preparing = tag.getBoolean("Preparing");
        data.inventory = tag.getCompound("Inventory");
        return data;
    }
    public BlockPos origin() { return origin; }
    public boolean groundPrepared() { return groundVersion >= 4 && !preparing; }
    public boolean needsDebrisCleanup() { return groundPrepared() && groundVersion < 5; }
    public void debrisCleaned() { groundVersion = 5; setDirty(); }
    public void setOrigin(BlockPos pos) { origin = pos.immutable(); groundVersion = 5; preparing = false; carving = surfaces = new long[0]; inventory = new CompoundTag(); progress = 0; setDirty(); }
    public void abortPreparation() { preparing = false; carving = surfaces = new long[0]; progress = 0; setDirty(); }
    public boolean preparing() { return preparing; }
    public int remaining() { return carving.length - progress; }
    public int totalWork() { return carving.length; }
    public BlockPos nextBlock() { return progress < carving.length ? BlockPos.of(carving[progress++]) : null; }
    public long[] surfaces() { return surfaces; }
    public CompoundTag inventory() { return inventory; }
    public void begin(BlockPos origin, long[] carving, long[] surfaces, CompoundTag inventory) {
        this.origin = origin.immutable(); this.carving = carving; this.surfaces = surfaces;
        this.inventory = inventory; progress = 0; preparing = true; groundVersion = 0; setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag) {
        if (origin != null) { tag.putLong("Origin", origin.asLong()); }
        tag.putInt("GroundVersion", groundVersion);
        tag.putBoolean("Preparing", preparing);
        if (preparing) {
            tag.putLongArray("Carving", carving); tag.putLongArray("Surfaces", surfaces);
            tag.putInt("Progress", progress); tag.put("Inventory", inventory.copy());
        }
        return tag;
    }
}
