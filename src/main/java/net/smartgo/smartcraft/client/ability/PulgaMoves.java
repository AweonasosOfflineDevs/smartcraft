package net.smartgo.smartcraft.client.ability;

import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * La Pulga's dribble repertoire. Every dribble plays a different move: its own body animation, its own path around
 * the enemy (local dash) and its own ball path. The move is derived from the combo count, so every client agrees
 * without extra network data, and the five moves all play before any repeats.
 *
 * Geometry is expressed in the dribble frame: {@code dir} = from Franco to the enemy (flat), {@code perp} = the side
 * he goes around ({@code dir} turned towards the server-chosen side).
 */
public enum PulgaMoves {
    /** Zidane roulette: a full turn on top of the ball, the ball dragged round under the sole. */
    RULETA("¡RULETA!", 11, SoundEvents.TRIDENT_RIPTIDE_1, false),
    /** Fake one way, cut the ball back across the body with the inside of the foot, go the other way. */
    RECORTE("¡RECORTE!", 9, SoundEvents.PLAYER_ATTACK_SWEEP, false),
    /** Heel flick: the ball loops over the enemy's head, Franco runs round and collects it behind. */
    SOMBRERITO("¡SOMBRERITO!", 13, SoundEvents.SLIME_JUMP_SMALL, true),
    /** Nutmeg: the ball goes between the enemy's legs, Franco round the side. */
    TUNEL("¡TÚNEL!", 10, SoundEvents.PLAYER_ATTACK_STRONG, true),
    /** Two step-overs (legs circling over the ball, body swaying), then the burst. */
    BICICLETA("¡BICICLETA!", 12, SoundEvents.PLAYER_ATTACK_NODAMAGE, false);

    final String title; final int ticks; final SoundEvent sound;
    /** The ball leaves Franco's feet (it has its own flight path). */
    final boolean flies;
    PulgaMoves(String title, int ticks, SoundEvent sound, boolean flies) { this.title = title; this.ticks = ticks; this.sound = sound; this.flies = flies; }

    private static final PulgaMoves[] ORDER = {RULETA, SOMBRERITO, RECORTE, TUNEL, BICICLETA};
    /** Move of the {@code combo}-th dribble (1-based) of this caster: a full cycle before any move repeats. */
    static PulgaMoves of(int caster, int combo) { return ORDER[Math.floorMod(combo - 1 + caster * 3, ORDER.length)]; }

    // ------------------------------------------------------------------ dash (local player only)
    record Waypoint(Vec3 at, int ticks) {}
    /** Path for Franco: p = his position, c = the enemy's. Total ticks stay just under the animation. */
    List<Waypoint> path(Vec3 p, Vec3 c, Vec3 dir, Vec3 perp) {
        return switch (this) {
            case RULETA -> List.of(new Waypoint(c.add(perp.scale(1.4)).subtract(dir.scale(.3)), 3),
                    new Waypoint(c.add(perp.scale(1.35)).add(dir.scale(.9)), 3), new Waypoint(c.add(dir.scale(2.4)).add(perp.scale(.3)), 4));
            case RECORTE -> List.of(new Waypoint(p.subtract(perp.scale(.6)).add(dir.scale(.25)), 2),
                    new Waypoint(c.add(perp.scale(1.4)), 3), new Waypoint(c.add(dir.scale(2.4)).add(perp.scale(.4)), 3));
            case SOMBRERITO -> List.of(new Waypoint(p.add(dir.scale(.15)), 3),
                    new Waypoint(c.add(perp.scale(1.5)), 4), new Waypoint(c.add(dir.scale(2.7)), 5));
            case TUNEL -> List.of(new Waypoint(p.add(dir.scale(.3)), 2),
                    new Waypoint(c.add(perp.scale(1.3)), 3), new Waypoint(c.add(dir.scale(2.5)), 4));
            case BICICLETA -> List.of(new Waypoint(p.add(dir.scale(.25)), 5),
                    new Waypoint(c.add(perp.scale(1.3)), 3), new Waypoint(c.add(dir.scale(2.5)).add(perp.scale(.3)), 3));
        };
    }

    // ------------------------------------------------------------------ ball
    /**
     * World position of the ball's centre {@code k} (0..1) into the move, or {@code atFeet} if the move leaves it there.
     * {@code from}/{@code target} are Franco's and the enemy's positions when the dribble started.
     */
    Vec3 ball(float k, Vec3 atFeet, Vec3 feet, float bodyYaw, Vec3 from, Vec3 target, float side, float radius, float spin) {
        Vec3 dir = new Vec3(target.x - from.x, 0, target.z - from.z);
        dir = dir.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0, bodyYaw) : dir.normalize();
        Vec3 forward = Vec3.directionFromRotation(0, bodyYaw), right = new Vec3(-forward.z, 0, forward.x);
        switch (this) {
            case SOMBRERITO -> {
                // Rolled back onto the heel, flicked up over the enemy, dropped behind him, collected on the run.
                if (k < .22F) return feet.add(forward.scale(Mth.lerp(k / .22F, .7, -.15))).add(0, radius + .25 * smooth(k / .22F), 0);
                Vec3 start = from.add(dir.scale(-.1)).add(0, radius + .25, 0), land = target.add(dir.scale(2.7)).add(0, radius, 0);
                float f = Mth.clamp((k - .22F) / .6F, 0, 1);
                double peak = 2.9 + .6;
                Vec3 flight = start.lerp(land, f).add(0, 4 * peak * f * (1 - f) * .62, 0);
                return k < .82F ? flight : land.lerp(atFeet, smooth((k - .82F) / .18F));
            }
            case TUNEL -> {
                if (k < .2F) return atFeet;
                Vec3 start = from.add(dir.scale(.7)).add(0, radius, 0), end = target.add(dir.scale(2.5)).add(0, radius, 0);
                float f = Mth.clamp((k - .2F) / .55F, 0, 1);
                Vec3 shot = start.lerp(end, 1 - (1 - f) * (1 - f));
                return k < .75F ? shot : end.lerp(atFeet, smooth((k - .75F) / .25F));
            }
            case RULETA -> {
                // Stays under the sole: it swings round with the body.
                Vec3 round = Vec3.directionFromRotation(0, bodyYaw - side * spin);
                return feet.add(round.scale(.5)).add(0, radius, 0);
            }
            case RECORTE -> {
                float fake = smooth(k / .35F) * (1 - smooth((k - .35F) / .2F)), cut = smooth((k - .35F) / .25F);
                return feet.add(forward.scale(.6)).add(right.scale(side * (-.45 * fake + .4 * cut * (1 - smooth((k - .8F) / .2F))))).add(0, radius, 0);
            }
            default -> {
                // Bicicleta: the ball waits still in front while the legs circle over it.
                return k < .55F ? feet.add(forward.scale(.55)).add(0, radius, 0) : atFeet;
            }
        }
    }

    // ------------------------------------------------------------------ body
    /** Whole-body channels: extra yaw (deg, may be a full turn), roll (deg), extra lean (deg), hop (blocks). */
    record Body(float twist, float roll, float lean, float hop, float drop) {}
    Body body(float k, float side) {
        return switch (this) {
            case RULETA -> new Body(-side * 360 * smooth(k / .85F), 0, -8 * Mth.sin(k * Mth.PI), .1F * Mth.sin(k * Mth.PI), .08F * Mth.sin(k * Mth.PI));
            case RECORTE -> {
                float fake = smooth(k / .35F) * (1 - smooth((k - .35F) / .2F)), cut = smooth((k - .35F) / .2F) * (1 - smooth((k - .75F) / .25F));
                yield new Body(side * (-30 * fake + 45 * cut), side * (-16 * fake + 22 * cut), 6 * cut, 0, .1F * (fake + cut));
            }
            case SOMBRERITO -> {
                float flick = Mth.sin(Mth.clamp(k / .3F, 0, 1) * Mth.PI), catchHop = Mth.sin(Mth.clamp((k - .78F) / .22F, 0, 1) * Mth.PI);
                yield new Body(side * 25 * smooth((k - .25F) / .3F) * (1 - smooth((k - .8F) / .2F)), 0, 14 * flick - 10 * catchHop, .25F * catchHop, 0);
            }
            case TUNEL -> {
                float poke = Mth.sin(Mth.clamp(k / .3F, 0, 1) * Mth.PI), step = Mth.sin(Mth.clamp((k - .25F) / .6F, 0, 1) * Mth.PI);
                yield new Body(side * 28 * step, side * 14 * step, 10 * poke, 0, .14F * poke);
            }
            case BICICLETA -> {
                float overs = Mth.clamp(k / .55F, 0, 1), sway = Mth.sin(overs * Mth.TWO_PI * 2) * (1 - smooth((k - .5F) / .1F));
                float burst = smooth((k - .55F) / .15F) * (1 - smooth((k - .85F) / .15F));
                yield new Body(sway * 22, sway * 16, 14 * burst, 0, .1F * (1 - burst) * Mth.sin(overs * Mth.PI));
            }
        };
    }

    /** Limbs on top of the running pose ({@code w} = blend weight, {@code lean} = body lean in radians, {@code out} = ±1 per side). */
    void limbs(HumanoidModel<?> model, ModelPart arm, ModelPart leg, boolean main, float out, float k, float side, float w, float lean) {
        switch (this) {
            case RULETA -> {
                // Arms wide for balance, the sole on the ball, the other leg pivoting.
                set(arm, w, -.2F, 0, 1.15F * out);
                set(leg, w, (main ? -.45F : .3F) - lean, 0, (main ? -.1F : .15F) * out);
            }
            case RECORTE -> {
                float cut = Mth.sin(Mth.clamp((k - .3F) / .4F, 0, 1) * Mth.PI);
                set(arm, w, out == side ? -.9F : .4F, 0, (out == side ? .5F : 1.0F) * out);
                if (main) set(leg, w * Math.max(cut, .3F), -.85F - lean, .3F * out, -.45F * out * cut);
            }
            case SOMBRERITO -> {
                float flick = Mth.sin(Mth.clamp(k / .3F, 0, 1) * Mth.PI), look = smooth((k - .25F) / .2F) * (1 - smooth((k - .8F) / .2F));
                // Heel up behind the body to scoop the ball over; then head up, following the ball.
                if (main) set(leg, w * flick, 1.55F - lean, 0, .1F * out);
                else set(leg, w * flick, -.25F - lean, 0, 0);
                set(arm, w, .6F * flick - .3F, 0, (.9F * flick + .35F) * out);
                model.head.xRot = Mth.lerp(w * look, model.head.xRot, -.75F - lean);
            }
            case TUNEL -> {
                float poke = Mth.sin(Mth.clamp(k / .3F, 0, 1) * Mth.PI);
                if (main) set(leg, w * poke, -1.05F - lean, 0, 0);
                set(arm, w, -.35F, 0, (.75F + .3F * poke) * out);
                model.head.xRot = Mth.lerp(w * poke, model.head.xRot, .35F - lean * .5F);
            }
            case BICICLETA -> {
                // Each leg in turn circles over the ball from inside to outside.
                float overs = Mth.clamp(k / .55F, 0, 1) * 2, phase = overs - (int)overs;
                boolean turn = ((int)overs % 2 == 0) == main;
                float circle = turn && overs < 2 ? Mth.sin(phase * Mth.PI) : 0;
                set(leg, w * (turn ? 1 : .5F), -.7F * circle - lean, 0, -out * .55F * Mth.sin(phase * Mth.TWO_PI) * circle);
                set(arm, w, -.15F, 0, .8F * out);
            }
        }
    }
    private static void set(ModelPart part, float w, float x, float y, float z) {
        part.xRot = Mth.lerp(w, part.xRot, x); part.yRot = Mth.lerp(w, part.yRot, y); part.zRot = Mth.lerp(w, part.zRot, z);
    }
    /** Blend in and out at the ends of the move. */
    static float envelope(float k) { return smooth(k / .12F) * smooth((1 - k) / .18F); }
    static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
}
