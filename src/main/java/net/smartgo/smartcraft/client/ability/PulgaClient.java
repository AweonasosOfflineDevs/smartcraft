package net.smartgo.smartcraft.client.ability;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Vector3f;

/**
 * Client side of "100 FPS: La Pulga": mirrors the server (which owns every decision), plays the animations
 * for every visible Franco, drives the local dribble dash, and draws the HUD (card, combo, dribble prompt, blue filter).
 * Every local state expires by time even if a packet is lost.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class PulgaClient {
    static final int SKY = 0x75C6FF, WHITE = 0xFFFFFF, DEEP = 0x1D5FBF;
    private static final DustParticleOptions SKY_DUST = new DustParticleOptions(new Vector3f(.45F, .78F, 1F), 1.1F);
    private static final DustParticleOptions WHITE_DUST = new DustParticleOptions(new Vector3f(1F, 1F, 1F), .9F);
    /** Animation lengths (ticks): dribble move, return to rest after the play. */
    private static final float RECOVER = 8;

    // ---- own HUD state (last values from the server, counted down locally between syncs)
    static int cooldown, phase, phaseRemaining, combo, opportunity, opportunityTarget, opportunityRemaining;
    static float damage;
    static boolean serverFullSet;
    private static boolean requestPending, consumed;
    private static long pendingUntil;
    /** Prompt result flash: +1 dribbled, -1 missed. */
    static int result; static long resultAt = -100; private static int lastOpportunity;
    static long comboAt = -100;
    private static PulgaMoves lastMove = PulgaMoves.RULETA;
    private static float filter;

    // ---- every visible Franco (including ourselves)
    static final class Cast {
        final int entity; int phase; long phaseStart; int combo;
        long dribbleAt = -100; float dribbleSide; int dribbleTarget = -1; long kickAt = -100; long endedAt = -1;
        Vec3 anchor; double roll; float introYaw;
        /** Current dribble move and where Franco and the enemy were when it started (ball paths are drawn from them). */
        PulgaMoves move = PulgaMoves.RULETA; Vec3 dribbleFrom = Vec3.ZERO, dribbleTargetPos = Vec3.ZERO;
        /** Progress (0..1) of the running dribble move, or -1. */
        float dribble(float partial) {
            float k = (AbilityClient.now() - dribbleAt + partial) / move.ticks;
            return k >= 0 && k <= 1 ? k : -1;
        }
        /** Recent feet positions (one per tick), newest first: speed trails. */
        final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        Cast(int entity) { this.entity = entity; }
        boolean running() { return endedAt < 0 && phase == PulgaAbility.Phase.RUNNING.ordinal(); }
        boolean shooting() { return endedAt < 0 && phase == PulgaAbility.Phase.SHOOTING.ordinal(); }
        float since(float partial) { return AbilityClient.now() - phaseStart + partial; }
        /** Activation intro: the run clock starts in the future (negative elapsed from the server). */
        boolean intro(float partial) { return running() && since(partial) < 0; }
        /** Ticks into the intro (0 .. INTRO_TICKS). */
        float introTime(float partial) { return since(partial) + PulgaBalance.INTRO_TICKS; }
    }
    /**
     * Itoshi Sae shot. The shared cinematic gives third person, letterbox, hidden HUD and a light zoom; the camera
     * itself (position on a circle around the chest, horizontal look) is placed by {@link #introCamera}.
     */
    private static final ModerationCinematic.Framing INTRO_SHOT = new ModerationCinematic.Framing(0, 0, 0, 62);
    /** Tick of the intro at which the pose snaps into place: the "bum" at the end of the spin. */
    private static final float INTRO_SNAP = PulgaBalance.INTRO_SPIN_TICKS;
    /** Camera offsets around Franco (degrees from his front): starts at his side, two turns, ends almost on his face. */
    private static final float CAM_START = 90, CAM_END = 8 - 720, CAM_REVEAL = 26;
    /** Camera distance from the chest during the spin and at the end of the slow dolly-in; chest height. */
    private static final float CAM_FAR = 3.6F, CAM_NEAR = 2.5F, CHEST = .95F;
    private static final java.lang.reflect.Method SET_POSITION = net.minecraftforge.fml.util.ObfuscationReflectionHelper
            .findMethod(net.minecraft.client.Camera.class, "m_90581_", Vec3.class);
    static final Map<Integer, Cast> CASTS = new HashMap<>();
    /** World effects: rings (activation, kick, blast) and discharge streaks. */
    record Effect(int kind, Vec3 at, int from, long start, float size) {}
    static final List<Effect> EFFECTS = new ArrayList<>();
    static final int RING = 0, STREAK = 1, FLASH = 2;
    private PulgaClient() {}

    // ------------------------------------------------------------------ packets
    public static void state(AbilityNetwork.PulgaState s) {
        if (s.combo() > combo && s.phase() == PulgaAbility.Phase.RUNNING.ordinal()) comboAt = AbilityClient.now();
        // A prompt that disappears without a dribble event was missed.
        if (lastOpportunity != 0 && s.opportunity() != lastOpportunity && result != 1 && s.phase() == PulgaAbility.Phase.RUNNING.ordinal()) { result = -1; resultAt = AbilityClient.now(); }
        if (s.opportunity() != 0 && s.opportunity() != lastOpportunity) {
            consumed = false; result = 0;
            AbilityClient.sound(SoundEvents.NOTE_BLOCK_PLING.value(), .35F, 1.9F);
        }
        lastOpportunity = s.opportunity();
        cooldown = s.cooldown(); serverFullSet = s.fullSet(); phase = s.phase(); phaseRemaining = s.phaseRemaining();
        combo = s.combo(); damage = s.damage(); opportunity = s.opportunity(); opportunityTarget = s.opportunityTarget();
        opportunityRemaining = s.opportunityRemaining(); requestPending = false;
    }
    public static void visual(AbilityNetwork.PulgaVisual v) {
        var mc = Minecraft.getInstance(); if (mc.level == null) return;
        long now = AbilityClient.now();
        PulgaAbility.Event event = PulgaAbility.Event.values()[Mth.clamp(v.event(), 0, PulgaAbility.Event.values().length - 1)];
        Vec3 at = new Vec3(v.x(), v.y(), v.z());
        if (event == PulgaAbility.Event.BLAST) {
            EFFECTS.add(new Effect(RING, at, -1, now, PulgaBalance.BLAST_RADIUS * 2.2F));
            EFFECTS.add(new Effect(FLASH, at, -1, now, PulgaBalance.BLAST_RADIUS));
            return;
        }
        Cast cast = CASTS.get(v.caster());
        if (v.phase() == PulgaAbility.Phase.IDLE.ordinal()) {
            if (cast != null && cast.endedAt < 0) cast.endedAt = now;
            if (isLocal(v.caster())) ModerationCinematic.cut(PulgaClient.class);
            return;
        }
        boolean fresh = cast == null || cast.endedAt >= 0;
        if (fresh) { cast = new Cast(v.caster()); CASTS.put(v.caster(), cast); }
        if (fresh || cast.phase != v.phase()) {
            cast.phase = v.phase(); cast.phaseStart = now - v.elapsed();
            if (cast.shooting()) cast.anchor = at;
            if (fresh && cast.running() && v.elapsed() < 3) EFFECTS.add(new Effect(RING, at, -1, now, 6));
            if (fresh && cast.running() && v.elapsed() < 0) {
                cast.anchor = at;
                PulgaMusic.start(cast);
                var caster = mc.level.getEntity(v.caster());
                cast.introYaw = caster != null ? caster.getYRot() : 0;
                if (isLocal(v.caster())) ModerationCinematic.film(PulgaClient.class, PulgaBalance.INTRO_TICKS + v.elapsed(), PulgaBalance.INTRO_TICKS, INTRO_SHOT);
            }
        }
        cast.combo = v.combo();
        switch (event) {
            case DRIBBLE -> {
                cast.dribbleAt = now; cast.dribbleSide = v.side(); cast.dribbleTarget = v.target();
                cast.move = PulgaMoves.of(v.caster(), v.combo()); cast.dribbleTargetPos = at;
                var caster = mc.level.getEntity(v.caster());
                cast.dribbleFrom = caster != null ? caster.position() : at;
                if (caster != null) mc.level.playLocalSound(caster.getX(), caster.getY(), caster.getZ(), cast.move.sound,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.2F, false);
                if (isLocal(v.caster())) { result = 1; resultAt = now; comboAt = now; lastMove = cast.move; Dash.start(v.target(), v.side(), cast.move); }
                burst(at.add(0, 1, 0), 18);
                EFFECTS.add(new Effect(RING, at, -1, now, 1.8F));
            }
            case KICK -> {
                cast.kickAt = now;
                EFFECTS.add(new Effect(RING, at, -1, now, 3.5F));
                EFFECTS.add(new Effect(FLASH, at, -1, now, .9F));
            }
            case DISCHARGE -> EFFECTS.add(new Effect(STREAK, at, v.caster(), now, 1));
            default -> { }
        }
    }
    private static void burst(Vec3 at, int count) {
        var level = Minecraft.getInstance().level; if (level == null) return;
        RandomSource r = level.random;
        for (int i = 0; i < count; i++) {
            Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian() * .5, r.nextGaussian()).normalize().scale(.25);
            level.addParticle(i % 2 == 0 ? SKY_DUST : WHITE_DUST, at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }
    static void clear() { CASTS.clear(); EFFECTS.clear(); Dash.stop(); }
    private static void reset() {
        clear(); cooldown = phase = phaseRemaining = combo = opportunity = opportunityRemaining = 0; opportunityTarget = -1;
        damage = 0; serverFullSet = false; requestPending = false; lastOpportunity = 0; result = 0; filter = 0;
    }

    // ------------------------------------------------------------------ queries
    static boolean isLocal(int entity) { var p = Minecraft.getInstance().player; return p != null && p.getId() == entity; }
    static Cast own() { var p = Minecraft.getInstance().player; return p == null ? null : CASTS.get(p.getId()); }
    static boolean running() { return phase == PulgaAbility.Phase.RUNNING.ordinal() && phaseRemaining > 0; }
    static boolean shooting() { Cast own = own(); return phase == PulgaAbility.Phase.SHOOTING.ordinal() && phaseRemaining > 0 || own != null && own.shooting(); }
    static boolean active() { return running() || shooting(); }
    /** Our own Franco is still in the activation intro. */
    static boolean posing() { Cast own = own(); return own != null && own.intro(0); }
    static boolean wearsFullSet() { var p = Minecraft.getInstance().player; return p != null && CharacterAbilities.fullSet(p, CharacterAbilities.FRANCO); }
    static boolean ready() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isAlive() && !p.isSpectator() && wearsFullSet() && serverFullSet && cooldown <= 0 && !active()
                && AbilityClient.muted <= 0 && AbilityClient.timeout <= 0 && !KannodiClient.locked();
    }
    /** R belongs to Franco while his full set is worn (or the play is running). */
    static boolean handlesKey() { return wearsFullSet() || active(); }
    static boolean promptOpen() { return running() && opportunity != 0 && opportunityRemaining > 0 && !consumed; }
    static void press() {
        if (requestPending) return;
        if (running()) {
            requestPending = true; pendingUntil = AbilityClient.now() + 20;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.PulgaAction(0, 0));
        } else if (ready()) {
            requestPending = true; pendingUntil = AbilityClient.now() + 20;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Use(CharacterAbilities.FRANCO, 0, false));
        } else if (!shooting()) AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .18F, .65F);
    }
    /**
     * Mouse buttons. Returns true when La Pulga used the click: a left click on an open prompt dribbles instead of
     * attacking; while shooting every click is swallowed. Otherwise the click keeps its normal behaviour.
     */
    static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
        if (shooting() || posing()) { event.setCanceled(true); event.setSwingHand(false); return true; }
        if (!event.isAttack() || !promptOpen()) return false;
        event.setCanceled(true); event.setSwingHand(false);
        consumed = true;
        AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.PulgaAction(1, opportunity));
        return true;
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { if (!CASTS.isEmpty() || cooldown > 0 || serverFullSet) reset(); return; }
        if (mc.isPaused()) return;
        cooldown = Math.max(0, cooldown - 1); phaseRemaining = Math.max(0, phaseRemaining - 1);
        opportunityRemaining = Math.max(0, opportunityRemaining - 1);
        if (requestPending && AbilityClient.now() > pendingUntil) requestPending = false;
        filter = Mth.approach(filter, active() ? 1 : 0, active() ? .17F : .12F);
        long now = AbilityClient.now();
        for (var it = CASTS.values().iterator(); it.hasNext(); ) {
            Cast cast = it.next();
            var entity = mc.level.getEntity(cast.entity);
            boolean stale = cast.endedAt >= 0 && now - cast.endedAt > RECOVER
                    || now - cast.phaseStart > PulgaBalance.RUN_TICKS + PulgaBalance.SHOT_TICKS + 100;
            if (stale || entity == null && cast.endedAt >= 0) { it.remove(); continue; }
            if (!(entity instanceof LivingEntity living)) continue;
            if (cast.intro(0)) { introParticles(living, cast, now); cast.trail.clear(); }
            else if (cast.running()) {
                Vec3 feet = living.position();
                Vec3 last = cast.trail.peekFirst();
                if (last != null) cast.roll += feet.subtract(last).horizontalDistance() / .22;
                cast.trail.addFirst(feet);
                while (cast.trail.size() > 9) cast.trail.removeLast();
                particles(living, cast, now);
                float dk = cast.dribble(0);
                if (dk >= 0 && cast.move.flies) {
                    Vec3 ball = PulgaRenderer.ballAt(cast, living, 0);
                    living.level().addParticle(ParticleTypes.END_ROD, ball.x, ball.y, ball.z, 0, 0, 0);
                    living.level().addParticle(SKY_DUST, ball.x, ball.y, ball.z, 0, 0, 0);
                }
            } else cast.trail.clear();
            if (cast.shooting()) shotParticles(living, cast, now);
        }
        EFFECTS.removeIf(e -> now - e.start > 20);
    }
    private static void particles(LivingEntity entity, Cast cast, long now) {
        var level = entity.level(); var r = level.random;
        double speed = entity.getDeltaMovement().horizontalDistance();
        int count = 1 + (int)Math.min(4, speed * 8);
        // Shed behind him (against his motion), never in front where the ball is.
        Vec3 behind = entity.position().subtract(entity.getDeltaMovement().multiply(1.5, 0, 1.5));
        for (int i = 0; i < count; i++) {
            double x = behind.x + r.nextGaussian() * .2, y = entity.getY() + .1 + r.nextDouble() * 1.6, z = behind.z + r.nextGaussian() * .2;
            level.addParticle(r.nextBoolean() ? SKY_DUST : WHITE_DUST, x, y, z, 0, .01, 0);
        }
        if ((now + cast.entity) % 3 == 0) level.addParticle(ParticleTypes.END_ROD, behind.x, entity.getY() + .2, behind.z, 0, .02, 0);
        long t = now - cast.phaseStart;
        if (t >= 0 && t < 2) burst(entity.position().add(0, 1, 0), 30);
    }
    /** Intro aura: albiceleste energy spiralling up around the pose, and a burst when the pose snaps in. */
    private static void introParticles(LivingEntity entity, Cast cast, long now) {
        var level = entity.level(); var r = level.random;
        float t = cast.introTime(0);
        for (int strand = 0; strand < 3; strand++) {
            double spin = t < INTRO_SNAP ? t * (.3 + .45 * t / INTRO_SNAP) : t * .75 - .15 * INTRO_SNAP;
            double angle = spin + strand * Mth.TWO_PI / 3, radius = .9 + .15 * Mth.sin(t * .3F + strand);
            double h = (t * .07 + strand * .33) % 1 * 2.1;
            level.addParticle(strand == 0 ? WHITE_DUST : SKY_DUST, entity.getX() + Math.cos(angle) * radius, entity.getY() + h,
                    entity.getZ() + Math.sin(angle) * radius, 0, .02, 0);
        }
        if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.END_ROD, entity.getX() + r.nextGaussian() * .6,
                entity.getY() + r.nextDouble() * 1.8, entity.getZ() + r.nextGaussian() * .6, 0, .03, 0);
        if ((int)t == (int)INTRO_SNAP) {
            burst(entity.position().add(0, .9, 0), 70);
            EFFECTS.add(new Effect(RING, entity.position(), -1, now, 7));
            EFFECTS.add(new Effect(RING, entity.position().add(0, .9, 0), -1, now, 3));
            EFFECTS.add(new Effect(FLASH, entity.position().add(0, 1, 0), -1, now, 1.3F));
            level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1.2F, .75F, false);
            level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1F, .6F, false);
        }
    }
    private static void shotParticles(LivingEntity entity, Cast cast, long now) {
        long t = now - cast.phaseStart;
        if (t > PulgaBalance.SHOT_KICK_TICK) return;
        var level = entity.level(); var r = level.random;
        Vec3 spot = PulgaAbility.ballSpot(entity);
        for (int i = 0; i < 3; i++) {
            Vec3 off = new Vec3(r.nextGaussian(), r.nextGaussian() * .6, r.nextGaussian()).normalize().scale(1.1);
            Vec3 from = spot.add(off), v = off.scale(-.12);
            level.addParticle(i == 0 ? ParticleTypes.END_ROD : SKY_DUST, from.x, from.y, from.z, v.x, v.y, v.z);
        }
    }

    // ------------------------------------------------------------------ local movement: lock while shooting, dribble dash
    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        if (!shooting() && !posing()) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.side != net.minecraftforge.fml.LogicalSide.CLIENT || event.player != mc.player) return;
        var player = event.player;
        if (event.phase == TickEvent.Phase.START) { Dash.tick(player); return; }
        Cast own = own();
        if (own != null && own.intro(0)) { player.setYRot(own.introYaw); player.setYHeadRot(own.introYaw); player.setXRot(0); }
        if (own != null && (own.shooting() || own.intro(0)) && own.anchor != null) {
            player.setSprinting(false);
            var v = player.getDeltaMovement(); player.setDeltaMovement(0, Math.min(0, v.y), 0);
            if (Math.abs(player.getX() - own.anchor.x) + Math.abs(player.getZ() - own.anchor.z) > 1.0E-3) player.setPos(own.anchor.x, player.getY(), own.anchor.z);
        }
    }
    /** The dribble itself: a few ticks of scripted velocity around the enemy and past it (normal physics, so walls stop it). */
    static final class Dash {
        private static int ticks = -1, leg, legTicks; private static Vec3 exit;
        private static List<PulgaMoves.Waypoint> path = List.of();
        static void start(int targetId, float sideSign, PulgaMoves move) {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || !(mc.level.getEntity(targetId) instanceof LivingEntity target)) return;
            Vec3 p = mc.player.position(), c = target.position();
            Vec3 dir = new Vec3(c.x - p.x, 0, c.z - p.z);
            if (dir.lengthSqr() < 1.0E-4) dir = Vec3.directionFromRotation(0, mc.player.getYRot());
            dir = dir.normalize();
            Vec3 perp = new Vec3(-dir.z, 0, dir.x).scale(sideSign);
            path = move.path(p, c, dir, perp);
            exit = dir.scale(.55);
            ticks = 0; leg = 0; legTicks = 0;
        }
        static void stop() { ticks = -1; }
        static boolean active() { return ticks >= 0; }
        static void tick(net.minecraft.world.entity.player.Player player) {
            if (ticks < 0) return;
            if (leg < path.size() && legTicks >= path.get(leg).ticks()) { leg++; legTicks = 0; }
            if (leg >= path.size()) { player.setDeltaMovement(exit.x, player.getDeltaMovement().y, exit.z); ticks = -1; return; }
            Vec3 goal = path.get(leg).at();
            int left = path.get(leg).ticks() - legTicks;
            legTicks++;
            Vec3 step = goal.subtract(player.position()); step = new Vec3(step.x, 0, step.z).scale(1.0 / Math.max(1, left));
            double speed = step.length();
            if (speed > PulgaBalance.DASH_MAX_SPEED) step = step.scale(PulgaBalance.DASH_MAX_SPEED / speed);
            player.setDeltaMovement(step.x, player.getDeltaMovement().y, step.z);
            ticks++;
        }
    }
    /**
     * Intro camera, every frame: orbits the chest at chest height looking straight at it (no pitch).
     * Spin: ease-in (slow start at his side, faster and faster through two turns). At the "bum" the speed drops
     * from ~50°/tick to ~4°/tick: ease-out over the last degrees while it dollies in on his front. Then it holds.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void introCamera(ViewportEvent.ComputeCameraAngles event) {
        Cast own = own();
        var mc = Minecraft.getInstance();
        if (own == null || !own.intro((float)event.getPartialTick()) || !ModerationCinematic.active() || mc.player == null
                || mc.options.getCameraType().isFirstPerson()) return;
        float t = own.introTime((float)event.getPartialTick());
        float spin = PulgaBalance.INTRO_SPIN_TICKS, reveal = PulgaBalance.INTRO_REVEAL_TICKS;
        float offset, distance;
        if (t < spin) {
            float k = t / spin;
            offset = CAM_START + (CAM_END + CAM_REVEAL - CAM_START) * (.1F * k + .9F * k * k);
            distance = CAM_FAR;
        } else {
            float k = Mth.clamp((t - spin) / reveal, 0, 1), out = 1 - (1 - k) * (1 - k) * (1 - k);
            offset = CAM_END + CAM_REVEAL * (1 - out);
            distance = Mth.lerp(1 - (1 - Mth.clamp((t - spin) / (reveal + PulgaBalance.INTRO_HOLD_TICKS), 0, 1)) * (1 - Mth.clamp((t - spin) / (reveal + PulgaBalance.INTRO_HOLD_TICKS), 0, 1)), CAM_FAR, CAM_NEAR);
        }
        float side = mc.player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1;
        Vec3 chest = mc.player.getPosition((float)event.getPartialTick()).add(0, CHEST, 0);
        Vec3 dir = Vec3.directionFromRotation(0, own.introYaw + side * offset);
        Vec3 want = chest.add(dir.scale(distance));
        var clip = mc.level.clip(new net.minecraft.world.level.ClipContext(chest, want, net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        if (clip.getType() != net.minecraft.world.phys.HitResult.Type.MISS) want = clip.getLocation().subtract(dir.scale(.25));
        try { SET_POSITION.invoke(event.getCamera(), want); } catch (ReflectiveOperationException e) { return; }
        Vec3 look = chest.subtract(want);
        float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
        // Impact shake right after the bum.
        float after = t - spin, shake = after >= 0 && after < 8 ? 3F * (1 - after / 8) : 0;
        event.setYaw(yaw + Mth.sin(t * 6.1F) * shake * .6F);
        event.setPitch(Mth.sin(t * 7.9F + 1) * shake);
        event.setRoll(Mth.sin(t * 9.3F + 2) * shake * .7F);
    }
    /** Punch-in of the field of view at the bum. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void introFov(ViewportEvent.ComputeFov event) {
        Cast own = own();
        if (own == null || !own.intro((float)event.getPartialTick()) || !ModerationCinematic.active()) return;
        float after = own.introTime((float)event.getPartialTick()) - PulgaBalance.INTRO_SPIN_TICKS;
        if (after >= 0 && after < 10) event.setFOV(event.getFOV() * (1 - .14F * (1 - after / 10)));
    }
    /** Kick: a short, hard shake for Franco. */
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        Cast own = own(); if (own == null) return;
        float since = AbilityClient.now() - own.kickAt + (float)event.getPartialTick();
        if (since < 0 || since > 10) return;
        float amount = 2.4F * (1 - since / 10F);
        event.setPitch(event.getPitch() + Mth.sin(since * 7.9F) * amount);
        event.setYaw(event.getYaw() + Mth.sin(since * 6.1F + 1) * amount * .7F);
        event.setRoll(event.getRoll() + Mth.sin(since * 9.3F + 2) * amount * .5F);
    }

    // ------------------------------------------------------------------ animation (vanilla limbs, like Kannodi)
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_PULGA", false, PulgaClient::limbs);
    private static final Set<Integer> LEANING = new HashSet<>();
    private static final float HIP = .72F;
    private static float smooth(float k) { k = Mth.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    private static float backOut(float k) { k = Mth.clamp(k, 0, 1) - 1; return 1 + 2.7F * k * k * k + 1.7F * k * k; }
    /** Weight of the whole pulga pose (fades in at activation, out after the play). */
    private static float weight(Cast cast, float partial) {
        if (cast.endedAt >= 0) return 1 - smooth((AbilityClient.now() - cast.endedAt + partial) / RECOVER);
        return 1;
    }
    /** Pose numbers for one frame: body lean (deg), twist (deg), roll (deg), kick channels. */
    private record Frame(float weight, float lean, float twist, float roll, float activation, float dribble, float side,
            float windup, float kick, float follow, float tremble, float sae, float drop, PulgaMoves move, float dk) {}
    /** Intro pose weight: a hint of the lunge while gathering energy during the spin, full snap at the bum. */
    static float saeWeight(float introTime) {
        if (introTime < INTRO_SNAP - 3) return .3F * smooth(introTime / 8);
        return Mth.lerp(backOut((introTime - INTRO_SNAP + 3) / 4), .3F, 1);
    }
    private static Frame frame(Cast cast, float partial) {
        float w = weight(cast, partial), t = cast.since(partial);
        if (cast.running() || cast.endedAt >= 0 && cast.phase == PulgaAbility.Phase.RUNNING.ordinal()) {
            // Itoshi Sae pose: snaps in during the intro, melts into the sprinter's start when the run begins.
            float sae = t < 0 ? saeWeight(t + PulgaBalance.INTRO_TICKS) : 1 - smooth(t / 5);
            float activation = t < 0 ? 0 : (1 - smooth(t / PulgaBalance.ACTIVATION_TICKS)) * (1 - sae);
            float dk = cast.dribble(partial), dribble = dk < 0 ? 0 : PulgaMoves.envelope(dk);
            PulgaMoves.Body b = dk < 0 ? new PulgaMoves.Body(0, 0, 0, 0, 0) : cast.move.body(dk, cast.dribbleSide);
            float lean = (Mth.lerp(sae, Mth.lerp(activation, 15, 28), 30) + b.lean() * dribble) * w;
            // The roulette's full turn is not faded by the envelope (a turn cut short would snap back).
            float twist = cast.move == PulgaMoves.RULETA ? b.twist() : b.twist() * dribble;
            return new Frame(w, lean, twist * w, b.roll() * dribble * w, activation * w, dribble * w,
                    cast.dribbleSide, 0, 0, 0, 0, sae * w, (.2F * Math.min(1, sae) + (b.drop() - b.hop()) * dribble) * w, cast.move, dk);
        }
        // Shooting (or recovering from it).
        float kickTick = PulgaBalance.SHOT_KICK_TICK;
        float windup = smooth(t / 6) , kick = t < kickTick ? 0 : backOut((t - kickTick) / 3);
        float follow = t < kickTick + 3 ? 0 : smooth((t - kickTick - 3) / (PulgaBalance.SHOT_TICKS - kickTick - 3));
        float tremble = t < kickTick ? smooth((t - 4) / (kickTick - 4)) : 0;
        float lean = Mth.lerp(kick, -6 * windup, -17) * (1 - follow);
        return new Frame(w * (1 - follow * .9F), lean * w, 0, 0, 0, 0, 0, windup, kick, follow, tremble, 0, 0, cast.move, -1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        Cast cast = CASTS.get(player.getId());
        if (cast == null) return;
        Frame f = frame(cast, event.getPartialTick());
        if (f.weight <= 0) return;
        if (cast.shooting() || cast.intro(event.getPartialTick())) player.yBodyRot = player.yBodyRotO = player.getYHeadRot();
        var model = event.getRenderer().getModel(); model.rightArmPose = POSE; model.leftArmPose = POSE; model.crouching = false;
        var stack = event.getPoseStack(); stack.pushPose(); LEANING.add(player.getId());
        float time = player.tickCount + event.getPartialTick(), s = f.tremble;
        stack.translate(Mth.sin(time * 9.7F) * .02F * s, -f.drop, Mth.cos(time * 8.3F) * .02F * s);
        float body = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
        stack.translate(0, HIP, 0);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - body));
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-f.twist));
        stack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(f.roll));
        stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-f.lean));
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(body - 180));
        stack.translate(0, -HIP, 0);
    }
    @SubscribeEvent(receiveCanceled = true) public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        if (LEANING.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        Cast cast = CASTS.get(entity.getId()); if (cast == null) return;
        float partial = Minecraft.getInstance().getFrameTime();
        Frame f = frame(cast, partial);
        float out = arm == HumanoidArm.RIGHT ? 1 : -1, lean = f.lean * Mth.DEG_TO_RAD;
        ModelPart limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart leg = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
        boolean kicking = arm == entity.getMainArm();
        float tremble = Mth.sin((entity.tickCount + partial) * 12F + out) * .05F * f.tremble;
        if (cast.running() || cast.endedAt >= 0 && cast.phase == PulgaAbility.Phase.RUNNING.ordinal()) {
            // Sprint: exaggerated arm and leg swing on top of the vanilla walk cycle, body leaning in.
            float swingArm = limb.xRot * 1.7F, swingLeg = leg.xRot * 1.5F;
            limb.xRot = Mth.lerp(f.weight, limb.xRot, swingArm - .25F);
            leg.xRot = Mth.lerp(f.weight, leg.xRot, swingLeg - lean);
            // Activation: sprinter's start, arms back, one leg forward.
            limb.xRot = Mth.lerp(f.activation, limb.xRot, .95F); limb.zRot = Mth.lerp(f.activation, limb.zRot, .3F * out);
            leg.xRot = Mth.lerp(f.activation, leg.xRot, (kicking ? .45F : -.55F) - lean);
            model.head.xRot = Mth.lerp(f.weight, model.head.xRot, model.head.xRot - lean * .8F);
            // Dribble: the move's own legs, arms and head.
            if (f.dk >= 0 && f.dribble > 0) f.move.limbs(model, limb, leg, kicking, out, f.dk, f.side, f.dribble, lean);
            if (f.sae > 0) sae(model, entity, arm, limb, leg, f, lean, partial);
            return;
        }
        // Shot: wind-up (kicking leg back, arms out), charge (trembling), the kick (leg whips through), follow-through.
        float back = .95F + .4F * smooth((cast.since(partial) - 5) / 7);
        float legX, armX, armZ;
        if (kicking) {
            legX = Mth.lerp(f.kick, Mth.lerp(f.windup, leg.xRot, back + tremble), -1.75F);
            armX = Mth.lerp(f.kick, Mth.lerp(f.windup, limb.xRot, .7F), -.75F); armZ = Mth.lerp(f.windup, limb.zRot, .3F * out);
        } else {
            legX = Mth.lerp(f.windup, leg.xRot, -.25F);
            armX = Mth.lerp(f.kick, Mth.lerp(f.windup, limb.xRot, -.95F + tremble), .85F); armZ = Mth.lerp(f.windup, limb.zRot, .7F * out);
        }
        float k = 1 - f.follow;
        leg.xRot = Mth.lerp(k, leg.xRot, legX - lean); limb.xRot = Mth.lerp(k, limb.xRot, armX); limb.zRot = Mth.lerp(k, limb.zRot, armZ);
        model.head.xRot = Mth.lerp(k, model.head.xRot, model.head.xRot - lean * .6F);
    }

    /**
     * Itoshi Sae's stance: deep lunge, the off-side foot forward on the ball, the other leg stretched back,
     * body low and leaning in, arms thrown wide and back like wings, chin up at the camera.
     * Leg angles are world angles minus the body lean, so the feet stay planted however far he leans.
     */
    private static void sae(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm, ModelPart limb, ModelPart leg, Frame f, float lean, float partial) {
        float out = arm == HumanoidArm.RIGHT ? 1 : -1, k = f.sae;
        boolean front = arm != entity.getMainArm();
        float flutter = Mth.sin((entity.tickCount + partial) * .35F + out) * .06F;
        leg.xRot = Mth.lerp(k, leg.xRot, (front ? -.8F : .75F) - lean);
        leg.yRot = Mth.lerp(k, leg.yRot, front ? -.15F * out : .1F * out);
        leg.zRot = Mth.lerp(k, leg.zRot, (front ? -.06F : .1F) * out);
        limb.xRot = Mth.lerp(k, limb.xRot, .55F + flutter);
        limb.yRot = Mth.lerp(k, limb.yRot, -.25F * out);
        limb.zRot = Mth.lerp(k, limb.zRot, (1.2F + flutter) * out);
        model.head.xRot = Mth.lerp(k, model.head.xRot, -lean * .95F - .12F);
        model.head.yRot = Mth.lerp(k, model.head.yRot, 0);
    }

    // ------------------------------------------------------------------ HUD
    /** Whether Franco's card is on screen (Exio's card stacks above it). */
    public static boolean cardVisible() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.FRANCO)) return true;
        return cooldown > 0 || active();
    }
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof RolesRadialScreen) return;
        int pieces = 0;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.FRANCO)) pieces++;
        if (pieces > 0 || cooldown > 0 || active()) {
            int w = 158, h = 32;
            float scale = Mth.clamp(width / 640F, .6F, .85F);
            int below = (KannodiClient.cheemsCardVisible() ? 1 : 0) + (KannodiClient.cardVisible() ? 1 : 0);
            g.pose().pushPose();
            g.pose().translate(width - 6 - w * scale, height - 6 - h * scale - below * (h * scale + 4), 0); g.pose().scale(scale, scale, 1);
            card(g, mc.font, w, h, pieces);
            g.pose().popPose();
        }
        if (active()) combo(g, mc.font, width, height);
        prompt(g, mc.font, width, height, partial);
    }
    private static void card(GuiGraphics g, Font font, int w, int h, int pieces) {
        String text; float progress; int color;
        if (running()) {
            color = SKY; text = "Corriendo · " + seconds(phaseRemaining) + " · R: disparar";
            progress = phaseRemaining / (float)PulgaBalance.RUN_TICKS;
        } else if (shooting()) {
            color = WHITE; text = "¡Golpe final! · " + Math.round(damage) + " HP"; progress = 1;
        } else if (cooldown > 0) {
            color = 0x51708F; text = "Recarga · " + ((cooldown + 19) / 20) + " s";
            progress = 1 - cooldown / (float)PulgaBalance.COOLDOWN_TICKS;
        } else if (pieces < 4 || !serverFullSet) {
            color = 0x58695D; text = "Conjunto incompleto"; progress = pieces / 4F;
        } else if (AbilityClient.muted > 0 || AbilityClient.timeout > 0) {
            color = ModerationUi.RED; text = AbilityClient.muted > 0 ? "Bloqueada · MUTE" : "Bloqueada · TIMEOUT"; progress = 0;
        } else {
            color = SKY; text = "Disponible [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "]"; progress = 1;
        }
        ModerationUi.panel(g, 0, 0, w, h, color, 1);
        CharacterIcons.astolfo(g, 4, 5, 22);
        g.drawString(font, "100 FPS · LA PULGA", 30, 4, SKY, false);
        for (int i = 0; i < 4; i++) g.fill(w - 24 + i * 5, 6, w - 21 + i * 5, 9, i < pieces ? 0xFF75C6FF : 0xFF3F4A42);
        g.drawString(font, font.plainSubstrByWidth(text, w - 36), 30, 15, ModerationUi.TEXT, false);
        g.fill(30, 26, w - 6, 28, 0xFF344138);
        g.fill(30, 26, 30 + (int)((w - 36) * Mth.clamp(progress, 0, 1)), 28, 0xFF000000 | color);
    }
    /** Combo counter and stored power, right of the crosshair. */
    private static void combo(GuiGraphics g, Font font, int width, int height) {
        long now = AbilityClient.now();
        float pulse = 1 + .35F * Math.max(0, 1 - (now - comboAt) / 8F);
        int x = width / 2 + 70, y = height / 2 - 22;
        g.drawString(font, "REGATES", x, y, ModerationUi.alpha(SKY, 1), true);
        g.pose().pushPose();
        g.pose().translate(x, y + 11, 0); g.pose().scale(2.2F * pulse, 2.2F * pulse, 1);
        g.drawString(font, "x" + combo, 0, 0, combo > 0 ? 0xFFFFFFFF : 0xFF9FB4C8, true);
        g.pose().popPose();
        float power = Mth.clamp(damage / PulgaBalance.MAX_DAMAGE, 0, 1);
        int bw = 70, by = y + 34;
        g.fill(x, by, x + bw, by + 4, 0xAA0B1A2E);
        g.fill(x, by, x + (int)(bw * power), by + 4, 0xFF75C6FF);
        g.fill(x, by, x + (int)(bw * power), by + 1, 0xFFFFFFFF);
        g.drawString(font, Math.round(damage) + " / " + Math.round(PulgaBalance.MAX_DAMAGE) + " HP", x, by + 6, 0xFFE8EDD8, true);
    }
    /** "¡REGATE! [Clic izquierdo]" with its reaction bar; then the result flash. */
    private static void prompt(GuiGraphics g, Font font, int width, int height, float partial) {
        long now = AbilityClient.now();
        int cx = width / 2, y = height / 2 + 26;
        if (running() && opportunity != 0 && opportunityRemaining > 0) {
            float left = Mth.clamp((opportunityRemaining - partial) / PulgaBalance.DRIBBLE_WINDOW, 0, 1);
            boolean open = !consumed;
            float pop = open ? 1 + .12F * Mth.sin((now + partial) * 1.3F) : 1;
            g.pose().pushPose(); g.pose().translate(cx, y, 0); g.pose().scale(2 * pop, 2 * pop, 1);
            String title = "¡REGATE!";
            g.drawString(font, title, -font.width(title) / 2, 0, open ? 0xFFFFFFFF : 0x88FFFFFF, true);
            g.pose().popPose();
            String hint = open ? "[Clic izquierdo]" : "...";
            g.drawString(font, hint, cx - font.width(hint) / 2, y + 19, open ? 0xFF75C6FF : 0x889FB4C8, true);
            int bw = 90, bx = cx - bw / 2, by = y + 30;
            int barColor = left > .5F ? 0xFF7CF07C : left > .25F ? 0xFFF8D86C : 0xFFFF6979;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 4, 0xAA0B1A2E);
            g.fill(bx, by, bx + (int)(bw * left), by + 3, open ? barColor : 0x669FB4C8);
            return;
        }
        float age = now - resultAt + partial;
        if (result == 0 || age > 14) return;
        float alpha = 1 - Math.max(0, (age - 8) / 6);
        String text = result > 0 ? lastMove.title + " +" + Math.round(PulgaBalance.DAMAGE_PER_DRIBBLE) + " HP" : "Fallado";
        int color = result > 0 ? ModerationUi.GOLD : 0x9FB4C8;
        g.pose().pushPose(); g.pose().translate(cx, y, 0); float s = result > 0 ? 1.6F + .4F * Math.max(0, 1 - age / 5) : 1.2F; g.pose().scale(s, s, 1);
        g.drawString(font, text, -font.width(text) / 2, 0, ModerationUi.alpha(color, alpha), true);
        g.pose().popPose();
    }
    /** Flash-style blue filter over the world (drawn below the rest of the HUD). */
    static void renderFilter(GuiGraphics g, float partial, int width, int height) {
        if (filter <= .01F) return;
        float f = filter;
        long now = AbilityClient.now();
        g.fill(0, 0, width, height, ModerationUi.alpha(0x1E4FA8, .16F * f));
        int edge = Math.max(30, width / 6);
        int strong = ModerationUi.alpha(0x1A55D8, .55F * f), soft = ModerationUi.alpha(0x7FD0FF, .18F * f), none = ModerationUi.alpha(0x1A55D8, 0);
        g.fillGradient(0, 0, width, edge, strong, none);
        g.fillGradient(0, height - edge, width, height, none, strong);
        SlowdownClient.horizontalGradient(g, 0, 0, edge, height, strong, none);
        SlowdownClient.horizontalGradient(g, width - edge, 0, width, height, none, strong);
        g.fillGradient(0, 0, width, height / 3, soft, ModerationUi.alpha(0x7FD0FF, 0));
        // Speed lines streaming out from the centre, re-rolled every tick.
        RandomSource r = RandomSource.create(now * 31L);
        float cx = width / 2F, cy = height / 2F, reach = (float)Math.hypot(cx, cy);
        for (int i = 0; i < 34; i++) {
            float angle = r.nextFloat() * Mth.TWO_PI, start = reach * (.42F + r.nextFloat() * .35F), length = reach * (.12F + r.nextFloat() * .3F);
            int color = ModerationUi.alpha(r.nextInt(3) == 0 ? 0xFFFFFF : 0x9EDBFF, (.18F + r.nextFloat() * .3F) * f);
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(angle));
            g.fill((int)start, 0, (int)(start + length), 1 + r.nextInt(2), color);
            g.pose().popPose();
        }
    }
    private static String seconds(int ticks) { return String.format(Locale.ROOT, "%.1f s", ticks / 20F); }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class PulgaClientRegistration {
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("pulga_filter", (gui, g, partial, width, height) -> { SlowdownClient.render(g, partial, width, height); renderFilter(g, partial, width, height); });
            event.registerAboveAll("pulga_ability", (gui, g, partial, width, height) -> render(g, partial, width, height));
        }
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(net.smartgo.smartcraft.entity.ModEntities.PULGA_BALL.get(), PulgaBallRenderer::new);
        }
    }
}
