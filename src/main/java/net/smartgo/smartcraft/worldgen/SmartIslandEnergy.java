package net.smartgo.smartcraft.worldgen;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared deterministic beam descriptions; no client classes, particles, collision or per-beam entities. */
public final class SmartIslandEnergy {
    public record Ray(Vec3 origin, float length, float coreWidth, float haloWidth, float phase,
                      float gapStart, float gapEnd) {}
    public static final int VIEW_DISTANCE = 256;

    public static List<Ray> layout(SmartFracturedIslands.Island island, BlockPos emitter, boolean test) {
        var random = RandomSource.create(island.seed() ^ 0x454E45524759L);
        var column = SmartFracturedIslands.column(island, 0, 0);
        Vec3 origin = new Vec3(island.center().getX() + 0.5 - emitter.getX(),
                island.center().getY() + column.bottom() - 0.03 - emitter.getY(),
                island.center().getZ() + 0.5 - emitter.getZ());
        float length = test ? 72 : 48 + random.nextInt(43);
        if (!test && random.nextInt(10) == 0) { length = 100 + random.nextInt(21); }
        return List.of(new Ray(origin, length, 0.85F + random.nextFloat() * 0.25F,
                2.2F + random.nextFloat() * 0.6F, random.nextFloat() * 6.283185F, -1, -1));
    }

    public static AABB bounds(BlockPos emitter, List<Ray> rays) {
        AABB bounds = new AABB(emitter);
        for (Ray ray : rays) {
            Vec3 top = ray.origin().add(emitter.getX(), emitter.getY(), emitter.getZ());
            bounds = bounds.minmax(new AABB(top.x - ray.haloWidth(), top.y - ray.length(), top.z - ray.haloWidth(),
                    top.x + ray.haloWidth(), top.y, top.z + ray.haloWidth()));
        }
        return bounds.inflate(4.5); // Include the wider inverted cone of orbiting fragments.
    }

    /**
     * Distance from the ray's origin to one block below the top of the first block under it (or its full length):
     * the rays stop at the first solid block or fluid they meet, one block into it. Blocks without collision do not stop them.
     */
    public static float reach(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos emitter, SmartIslandEnergy.Ray ray) {
        double ox = emitter.getX() + ray.origin().x, oy = emitter.getY() + ray.origin().y, oz = emitter.getZ() + ray.origin().z;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos(net.minecraft.util.Mth.floor(ox), 0, net.minecraft.util.Mth.floor(oz));
        int start = net.minecraft.util.Mth.floor(oy - 1.0E-3), lowest = Math.max(level.getMinBuildHeight(), net.minecraft.util.Mth.floor(oy - ray.length()));
        for (int y = start; y >= lowest; y--) {
            pos.setY(y);
            if (!level.isLoaded(pos)) return ray.length();
            var state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty())
                return net.minecraft.util.Mth.clamp((float) (oy - y), 1.0F, ray.length());
        }
        return ray.length();
    }
}
