package net.smartgo.smartcraft.dimension;

import java.lang.reflect.Field;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.worldgen.SmartMonument;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The spinning planet cube at the monument's centre. It is not made of blocks (blocks cannot
 * rotate), so its solidity comes from this oriented-box collision, shared by the renderer and
 * the client physics so that what you see is exactly what you stand on.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class SmartCore {
    /** Degrees per tick around the cube's own (tilted) vertical axis: 25% faster than the original 0.13. */
    public static final float SPEED = 0.13F * 1.25F;
    public static final float HALF = SmartMonument.CORE_HALF_SIZE;
    private static final float TILT_Z = (float) Math.toRadians(18), TILT_X = (float) Math.toRadians(12);
    private static final double REACH = HALF * Math.sqrt(3) + 4;
    private static Field aboveGround;

    public record Contact(Vec3 push, Vec3 normal, boolean floor) {}

    public static Vec3 center() { return Vec3.atCenterOf(SmartMonument.CENTER); }

    /** Local-to-world rotation at a given game time (ticks, fractional for rendering). */
    public static Quaternionf rotation(double time) {
        float spin = (float) Math.toRadians((time * SPEED) % 360);
        return new Quaternionf().rotationZ(TILT_Z).rotateX(TILT_X).rotateY(spin);
    }

    /** The spin axis in world space; the top face always faces along it. */
    public static Vector3f axis() { return new Quaternionf().rotationZ(TILT_Z).rotateX(TILT_X).transform(new Vector3f(0, 1, 0)); }

    /** Where a point resting on the cube is carried after one tick of rotation. */
    public static Vec3 carry(Vec3 point) {
        Vec3 c = center();
        Vector3f offset = new Vector3f((float) (point.x - c.x), (float) (point.y - c.y), (float) (point.z - c.z));
        new Quaternionf().rotationAxis((float) Math.toRadians(SPEED), axis()).transform(offset);
        return new Vec3(c.x + offset.x, c.y + offset.y, c.z + offset.z);
    }

    /**
     * Separating-axis test of an entity box against the cube's three face axes. Returns the
     * smallest push that frees the box, or null when it does not touch the cube. Upward faces
     * push straight up, so standing on the tilted top face never makes you slide.
     */
    public static Contact contact(AABB box, double time) {
        Vec3 c = center(), p = box.getCenter();
        Vec3 d = p.subtract(c);
        if (d.lengthSqr() > REACH * REACH) { return null; }
        Quaternionf q = rotation(time);
        Vector3f[] axes = {q.transform(new Vector3f(1, 0, 0)), q.transform(new Vector3f(0, 1, 0)), q.transform(new Vector3f(0, 0, 1))};
        double hx = box.getXsize() / 2, hy = box.getYsize() / 2, hz = box.getZsize() / 2;
        double best = Double.MAX_VALUE; Vec3 normal = null;
        for (Vector3f a : axes) {
            double distance = d.x * a.x + d.y * a.y + d.z * a.z;
            double reach = hx * Math.abs(a.x) + hy * Math.abs(a.y) + hz * Math.abs(a.z);
            double penetration = HALF + reach - Math.abs(distance);
            if (penetration <= 0) { return null; }
            if (penetration < best) {
                best = penetration;
                double sign = distance >= 0 ? 1 : -1;
                normal = new Vec3(a.x * sign, a.y * sign, a.z * sign);
            }
        }
        boolean floor = normal.y > 0.5;
        Vec3 push = floor ? new Vec3(0, best / normal.y + 1.0E-4, 0) : normal.scale(best + 1.0E-4);
        return new Contact(push, normal, floor);
    }

    /** True when the box rests on (or is touching) the cube's surface. */
    public static boolean touching(AABB box, double time) {
        return contact(box.inflate(0.1).expandTowards(0, -0.6, 0), time) != null;
    }

    /** A player standing on the cube has no blocks below; keep servers from treating that as flying. */
    @SubscribeEvent public static void serverTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !player.level().dimension().equals(SmartDimensionTravel.SMART)
                || !touching(player.getBoundingBox(), player.level().getGameTime())) { return; }
        try {
            if (aboveGround == null) { aboveGround = ObfuscationReflectionHelper.findField(ServerGamePacketListenerImpl.class, "f_9737_"); }
            aboveGround.setInt(player.connection, 0);
        } catch (RuntimeException | IllegalAccessException ignored) {
            // Worst case only affects dedicated servers without allow-flight; never crash the tick.
        }
    }
}
