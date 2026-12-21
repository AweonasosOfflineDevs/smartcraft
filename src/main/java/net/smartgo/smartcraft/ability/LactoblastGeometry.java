package net.smartgo.smartcraft.ability;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

/** Shared by the server (damage) and the client (visuals): same origins, same aim, same block collision. */
public final class LactoblastGeometry {
    private LactoblastGeometry() {}
    public record Beam(Vec3 start, Vec3 end, boolean blocked) {
        public double length() { return start.distanceTo(end); }
    }
    public static Vec3 forward(float yawDegrees) {
        float yaw = yawDegrees * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }
    public static Vec3 right(float yawDegrees) {
        float yaw = yawDegrees * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
    }
    /** Config-based emitter position (used by the server, and by the client while no rig reports bones). */
    public static Vec3 fallbackEmitter(Vec3 feet, float yawDegrees, int index) {
        double[] o = LactoblastBalance.EMITTER_OFFSETS[index];
        return feet.add(right(yawDegrees).scale(o[0])).add(0, o[1], 0).add(forward(yawDegrees).scale(o[2]));
    }
    /**
     * Traces one beam. The origin is first validated from inside the caster's hitbox, so pressing the
     * udder against a wall can never start a beam on the other side of it.
     */
    public static Beam trace(Level level, Entity caster, Vec3 feet, Vec3 origin, Vec3 direction) {
        Vec3 safe = feet.add(0, LactoblastBalance.SAFE_ORIGIN_HEIGHT, 0);
        BlockHitResult guard = level.clip(new ClipContext(safe, origin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        if (guard.getType() != HitResult.Type.MISS) return new Beam(guard.getLocation(), guard.getLocation(), true);
        Vec3 end = origin.add(direction.normalize().scale(LactoblastBalance.RANGE));
        BlockHitResult hit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? new Beam(origin, end, false) : new Beam(origin, hit.getLocation(), true);
    }
    /**
     * Server beams: config emitters + the caster's current camera direction. getLookAngle() uses yRot/xRot (what the
     * client sends as its camera); getViewVector() would use yHeadRot, which may lag or differ on the server.
     */
    public static Beam[] serverBeams(Entity caster) {
        Vec3 feet = caster.position(), dir = caster.getLookAngle();
        Beam[] beams = new Beam[LactoblastBalance.LASERS];
        for (int i = 0; i < beams.length; i++)
            beams[i] = trace(caster.level(), caster, feet, fallbackEmitter(feet, caster.getYRot(), i), dir);
        return beams;
    }
    /** Bitmask of the beams crossing a box (bit i = beam i). Beams pass through entities. */
    public static int hitMask(AABB box, Beam[] beams) {
        AABB thick = box.inflate(LactoblastBalance.BEAM_RADIUS);
        int mask = 0;
        for (int i = 0; i < beams.length; i++) {
            Beam beam = beams[i];
            if (beam.length() < 1.0E-4) continue;
            if (thick.contains(beam.start()) || thick.clip(beam.start(), beam.end()).isPresent()) mask |= 1 << i;
        }
        return mask;
    }
    public static AABB bounds(Beam[] beams) {
        AABB box = null;
        for (Beam beam : beams) {
            AABB b = new AABB(beam.start(), beam.end());
            box = box == null ? b : box.minmax(b);
        }
        return box == null ? new AABB(0, 0, 0, 0, 0, 0) : box.inflate(LactoblastBalance.BEAM_RADIUS);
    }
    public static int count(int mask) { return Integer.bitCount(mask); }
}
