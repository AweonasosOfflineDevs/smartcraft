package net.smartgo.smartcraft.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The beams across the corridor of the Command Centre's server room ({@link SmartMonumentSectorEight#corridor}). Where
 * they are depends on the time and nothing else, so the server that checks them and the client that draws them agree.
 * Everything is in the corridor's own coordinates: u across it, y from its floor, v along it.
 */
public final class SmartLaserFences {
    private SmartLaserFences() {}

    /** Over a low one one jumps, under a high one one crouches; a grid goes on and off, a sweep goes from side to side and a lift up and down. */
    private enum Kind { LOW, HIGH, GRID, SWEEP, LIFT }
    private record Fence(Kind kind, double v, int period, int beams) {}
    private static final Fence[] FENCES = {new Fence(Kind.LOW, 637.5, 0, 1), new Fence(Kind.HIGH, 642.5, 0, 1), new Fence(Kind.SWEEP, 647.5, 110, 5), new Fence(Kind.GRID, 652.5, 64, 5), new Fence(Kind.LIFT, 657.5, 90, 1),
            new Fence(Kind.LOW, 662.5, 0, 1), new Fence(Kind.SWEEP, 662.5, 80, 1), new Fence(Kind.GRID, 667.5, 52, 5), new Fence(Kind.SWEEP, 672.5, 90, 5), new Fence(Kind.LIFT, 676.5, 70, 1)};
    private static final double LEFT = SmartMonumentSectorEight.LANE0, RIGHT = SmartMonumentSectorEight.LANE1 + 1, HIGH = SmartMonumentSectorEight.LANE_HIGH, HALF = 0.04;
    /** Ticks a grid glimmers for before it comes on. */
    public static final int WARNING = 10;

    /** One beam, from corner to corner in the world; {@code live} false while it only glimmers. */
    public record Beam(Vec3 from, Vec3 to, boolean live) {}

    static List<Integer> lines() { List<Integer> lines = new ArrayList<>(); for (Fence fence : FENCES) { if (!lines.contains((int) fence.v)) { lines.add((int) fence.v); } } return lines; }
    private static double wave(double time, int period, double shift) { return Math.sin(Math.PI * 2 * (time % period / period + shift)); }
    private static Beam beam(double u0, double y0, double u1, double y1, double v, boolean live) { return new Beam(SmartMonumentSectorEight.inLane(u0, y0, v), SmartMonumentSectorEight.inLane(u1, y1, v), live); }

    public static List<Beam> beams(double time) {
        List<Beam> beams = new ArrayList<>();
        for (Fence fence : FENCES) {
            switch (fence.kind) {
                case LOW -> beams.add(beam(LEFT, 0.5, RIGHT, 0.5, fence.v, true));
                case HIGH -> beams.add(beam(LEFT, 1.68, RIGHT, 1.68, fence.v, true));
                case GRID -> {
                    double at = time % fence.period, off = fence.period * 0.45;
                    if (at >= off - WARNING) { for (int i = 0; i < fence.beams; i++) { double y = 0.4 + i * 0.8; beams.add(beam(LEFT, y, RIGHT, y, fence.v, at >= off)); } }
                }
                case SWEEP -> { for (int i = 0; i < fence.beams; i++) { double u = (LEFT + RIGHT) / 2 + 3.8 * wave(time, fence.period, i / (double) fence.beams); beams.add(beam(u, 0, u, HIGH, fence.v, true)); } }
                case LIFT -> { double y = 1.55 - 1.35 * wave(time, fence.period, 0.25); beams.add(beam(LEFT, y, RIGHT, y, fence.v, true)); }
            }
        }
        return beams;
    }
    /** Whether a body, a little forgiving at its edges, is in the way of a beam. */
    public static boolean touches(AABB body, double time) {
        AABB core = body.deflate(0.08);
        for (Beam beam : beams(time)) { if (beam.live && new AABB(beam.from, beam.to).inflate(HALF).intersects(core)) { return true; } }
        return false;
    }
}
