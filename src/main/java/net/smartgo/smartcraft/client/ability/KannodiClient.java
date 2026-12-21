package net.smartgo.smartcraft.client.ability;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.client.armor.KannodiRig;
import net.smartgo.smartcraft.network.AbilityNetwork;

/**
 * Client side of Lactoblast MK-IV: purely presentation + input lock. The server owns every decision;
 * this class only mirrors it, and every local state expires by time even if a packet is lost.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class KannodiClient {
    // ---- own HUD state, last values sent by the server (counted down locally between syncs)
    static int cooldown, phase, phaseRemaining;
    /** Length of the cooldown in progress (Lactosil's is shorter than Lactoblast's), for the HUD bar. */
    private static int cooldownTotal = LactoblastBalance.COOLDOWN_TICKS;
    static boolean serverFullSet;
    private static boolean requestPending;
    private static long pendingUntil;

    // ---- every visible caster (including ourselves)
    static final class Cast {
        final int entity; long start; Vec3 anchor; long endedAt = -1; float endElapsed; LoopSound loop;
        /** Release shockwave particles already spawned. */
        boolean burst;
        Cast(int entity) { this.entity = entity; }
        boolean ended(long now) { return endedAt >= 0 || now - start >= LactoblastBalance.TOTAL_TICKS; }
        long endTime() { return endedAt >= 0 ? endedAt : start + LactoblastBalance.TOTAL_TICKS; }
        float endElapsedTicks() { return endedAt >= 0 ? endElapsed : LactoblastBalance.TOTAL_TICKS; }
        boolean firing(long now) { return !ended(now) && now - start >= LactoblastBalance.CHARGE_TICKS; }
    }
    static final Map<Integer, Cast> CASTS = new HashMap<>();
    private KannodiClient() {}

    // ------------------------------------------------------------------ packets
    public static void state(AbilityNetwork.KannodiState state) {
        if (state.cooldown() > cooldown) cooldownTotal = Math.max(1, state.cooldown());
        cooldown = state.cooldown(); serverFullSet = state.fullSet();
        phase = state.phase(); phaseRemaining = state.phaseRemaining(); requestPending = false;
        KannodiPassivesClient.state(state);
    }
    public static void visual(AbilityNetwork.LactoblastVisual packet) {
        if (Minecraft.getInstance().level == null) return;
        long now = AbilityClient.now();
        Cast cast = CASTS.get(packet.caster());
        if (packet.phase() == LactoblastAbility.Phase.IDLE.ordinal()) {
            if (cast != null && cast.endedAt < 0) { cast.endElapsed = Math.min(now - cast.start, LactoblastBalance.TOTAL_TICKS); cast.endedAt = now; }
            if (isLocal(packet.caster())) ModerationCinematic.cut(KannodiClient.class);
            return;
        }
        boolean fresh = cast == null || cast.ended(now);
        if (fresh) { cast = new Cast(packet.caster()); CASTS.put(packet.caster(), cast); }
        cast.start = now - packet.elapsed(); cast.anchor = new Vec3(packet.x(), packet.y(), packet.z());
        // Same cinematic as CheemsFroger: frontal shot of the crouch and the release; it cuts back to the
        // player's own view a few ticks after the beams burst out.
        if (fresh && isLocal(packet.caster()))
            ModerationCinematic.film(KannodiClient.class, packet.elapsed(), CINEMATIC_TICKS, CINEMATIC);
    }
    /** Shot length: the whole charge plus the instant of the release. */
    private static final int CINEMATIC_TICKS = LactoblastBalance.CHARGE_TICKS + 7;
    /** Wider than the mage shot so the full body (legs apart, torso bent) fits. */
    private static final ModerationCinematic.Framing CINEMATIC = new ModerationCinematic.Framing(24, 10, 6, 46);
    private static boolean isLocal(int entity) { var p = Minecraft.getInstance().player; return p != null && p.getId() == entity; }
    /** Level changed (dimension/world): drop visuals only; the server-synced cooldown must survive. */
    static void clear() {
        for (Cast cast : CASTS.values()) if (cast.loop != null) cast.loop.finish();
        CASTS.clear();
    }
    /** Disconnected: forget everything; nothing is "available" again until the server syncs. */
    private static void reset() {
        clear(); cooldown = phase = phaseRemaining = 0; serverFullSet = false; requestPending = false;
    }

    // ------------------------------------------------------------------ queries
    private static Cast own() { var p = Minecraft.getInstance().player; return p == null ? null : CASTS.get(p.getId()); }
    private static boolean serverActive() {
        return (phase == LactoblastAbility.Phase.CHARGING.ordinal() || phase == LactoblastAbility.Phase.FIRING.ordinal()) && phaseRemaining > 0;
    }
    /** Movement/interaction lock of the local player. */
    public static boolean locked() { Cast own = own(); return own != null && !own.ended(AbilityClient.now()) || serverActive(); }
    static boolean wearsFullSet() {
        var p = Minecraft.getInstance().player; return p != null && CharacterAbilities.fullSet(p, CharacterAbilities.KANNODI);
    }
    /** "Available" is only shown when the SERVER said: full set, no cooldown, not channeling. */
    static boolean ready() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isAlive() && !p.isSpectator() && wearsFullSet() && serverFullSet && cooldown <= 0
                && !locked() && AbilityClient.muted <= 0 && AbilityClient.timeout <= 0;
    }
    /** R belongs to Kannodi while the full set is worn (or the ability is running). */
    static boolean handlesKey() { return wearsFullSet() || locked(); }
    /** R: aims Lactosil (or cancels the aim); once evolved, fires Lactoblast at once. */
    static void press() {
        if (locked()) return;
        if (LactosilClient.aiming()) { LactosilClient.cancel(true); return; }
        if (!ready() || requestPending) { AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .18F, .65F); return; }
        if (LactosilClient.evolved()) {
            requestPending = true; pendingUntil = AbilityClient.now() + 20;
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.Use(CharacterAbilities.KANNODI, -1, false));
        } else LactosilClient.toggle();
    }
    public static KannodiRig.Pose pose(int entityId, float partial) {
        Cast cast = CASTS.get(entityId);
        if (cast == null) return KannodiRig.Pose.REST;
        long now = AbilityClient.now();
        if (!cast.ended(now)) return KannodiRig.timeline(now - cast.start + partial);
        float since = now - cast.endTime() + partial;
        return since > LactoblastBalance.RECOVER_TICKS ? KannodiRig.Pose.REST : KannodiRig.recovery(cast.endElapsedTicks(), since);
    }
    static LactoblastGeometry.Beam[] beams(LivingEntity entity, float partial) {
        Vec3 feet = entity.getPosition(partial), dir = entity.getViewVector(partial);
        float yaw = entity.getViewYRot(partial);
        LactoblastGeometry.Beam[] beams = new LactoblastGeometry.Beam[LactoblastBalance.LASERS];
        for (int i = 0; i < beams.length; i++)
            beams[i] = LactoblastGeometry.trace(entity.level(), entity, feet, KannodiRig.emitter(entity, i, feet, yaw), dir);
        return beams;
    }

    // ------------------------------------------------------------------ tick: timers, cleanup, particles, loop sound
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { if (!CASTS.isEmpty() || cooldown > 0 || serverFullSet) reset(); return; }
        if (!mc.isPaused()) { cooldown = Math.max(0, cooldown - 1); phaseRemaining = Math.max(0, phaseRemaining - 1); }
        if (requestPending && AbilityClient.now() > pendingUntil) requestPending = false;
        long now = AbilityClient.now();
        Iterator<Cast> iterator = CASTS.values().iterator();
        while (iterator.hasNext()) {
            Cast cast = iterator.next();
            var entity = mc.level.getEntity(cast.entity);
            boolean expired = cast.ended(now) && now - cast.endTime() > LactoblastBalance.RECOVER_TICKS;
            if (expired || entity == null && cast.ended(now) || now - cast.start > LactoblastBalance.TOTAL_TICKS + 200) {
                if (cast.loop != null) cast.loop.finish();
                iterator.remove(); continue;
            }
            if (!(entity instanceof LivingEntity living) || mc.isPaused()) continue;
            if (cast.firing(now) && cast.loop == null) { cast.loop = new LoopSound(living, cast); mc.getSoundManager().play(cast.loop); }
            LactoblastRenderer.particles(living, cast, now);
        }
    }

    // ------------------------------------------------------------------ camera shake of the caster
    @SubscribeEvent public static void shakeCamera(ViewportEvent.ComputeCameraAngles event) {
        Cast own = own(); if (own == null) return;
        long now = AbilityClient.now(); float t = now - own.start + (float)event.getPartialTick();
        float amount;
        if (!own.ended(now) && t < LactoblastBalance.CHARGE_TICKS) amount = .25F * Mth.clamp((t - 6) / 24F, 0, 1);
        else if (own.firing(now)) { float since = t - LactoblastBalance.CHARGE_TICKS; amount = .45F + 2.2F * Math.max(0, 1 - since / 10F); }
        else return;
        event.setPitch(event.getPitch() + Mth.sin(t * 7.3F) * amount);
        event.setYaw(event.getYaw() + Mth.sin(t * 5.9F + 1) * amount * .8F);
        event.setRoll(event.getRoll() + Mth.sin(t * 9.7F + 2) * amount * .6F);
    }

    // ------------------------------------------------------------------ input lock (server enforces it too)
    @SubscribeEvent public static void input(MovementInputUpdateEvent event) {
        if (!locked()) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }
    /** Runs before LocalPlayer.sendPosition, so the server receives the anchored position. */
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || event.side != net.minecraftforge.fml.LogicalSide.CLIENT || event.player != mc.player || !locked()) return;
        var player = event.player;
        player.setDeltaMovement(Vec3.ZERO); player.setSprinting(false);
        Cast own = own();
        if (own != null && own.anchor != null && player.position().distanceToSqr(own.anchor) > 1.0E-6) player.setPos(own.anchor);
    }

    // ------------------------------------------------------------------ placeholder pose with vanilla limbs
    // Charge (like a super transformation): hunched forward, fists clenched low in front, legs wide, shaking harder
    // as the energy builds. Release: snaps upright with the chest out, arms flung down and back, head up, screaming.
    /** Whole-body lean in degrees: forward while charging, backward on the release. */
    private static final float LEAN_CHARGE = 30, LEAN_RELEASE = -13;
    /** Hip height in blocks (player model, scaled): the body bends around it, the legs stay planted. */
    private static final float HIP = .72F;
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SMARTCRAFT_LACTOBLAST", false, KannodiClient::limbs);
    private static final Set<Integer> LEANING = new HashSet<>();
    private static float lean(KannodiRig.Pose p) { return Mth.lerp(p.burst(), p.crouch() * LEAN_CHARGE, LEAN_RELEASE); }
    /** Trembling amount: grows with the charge, kicks on the release, small rumble while firing. */
    private static float shake(KannodiRig.Pose p) { return p.crouch() * (.35F + .65F * p.emitterCharge()) + p.channel() * .25F; }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntity();
        if (!CASTS.containsKey(player.getId())) return;
        KannodiRig.Pose p = pose(player.getId(), event.getPartialTick());
        if (p.rest()) return;
        // Square the body to the aim so the udder (and the beams) face where the camera looks.
        player.yBodyRot = player.yBodyRotO = player.getYHeadRot();
        if (KannodiRig.modelDrivesBody()) return;
        var model = event.getRenderer().getModel(); model.rightArmPose = POSE; model.leftArmPose = POSE;
        model.crouching = false;
        // The vanilla model resets the torso angle after the arm poses run, so bend the whole body here
        // (around the hips) and counter-rotate the legs and head in limbs().
        var stack = event.getPoseStack(); stack.pushPose(); LEANING.add(player.getId());
        float time = player.tickCount + event.getPartialTick(), s = shake(p);
        stack.translate(Mth.sin(time * 9.3F) * .022F * s, Mth.sin(time * 13.1F) * .012F * s, Mth.cos(time * 8.1F) * .022F * s);
        stack.translate(0, HIP, 0);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - player.yBodyRot));
        stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-lean(p)));
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(player.yBodyRot - 180));
        stack.translate(0, -HIP, 0);
    }
    @SubscribeEvent(receiveCanceled = true) public static void renderPlayerPost(RenderPlayerEvent.Post event) {
        if (LEANING.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }
    private static void limbs(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        KannodiRig.Pose p = pose(entity.getId(), Minecraft.getInstance().getFrameTime());
        float out = arm == HumanoidArm.RIGHT ? 1 : -1, time = entity.tickCount + Minecraft.getInstance().getFrameTime();
        float lean = lean(p) * Mth.DEG_TO_RAD, crouch = p.crouch(), burst = p.burst(), tremble = Mth.sin(time * 11F + out) * .05F * shake(p);
        // Arms. Charge: fists low in front of the hips, elbows out. Release: flung down, out and back.
        ModelPart limb = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        limb.xRot = Mth.lerp(burst, Mth.lerp(crouch, limb.xRot, -.42F + tremble), .42F);
        limb.yRot = Mth.lerp(burst, Mth.lerp(crouch, limb.yRot, .25F * out), -.15F * out);
        limb.zRot = Mth.lerp(burst, Mth.lerp(crouch, limb.zRot, .32F * out + tremble), .62F * out + tremble * .5F);
        // Legs: wide stance, kept vertical while the body leans (one foot slightly ahead).
        ModelPart leg = arm == HumanoidArm.RIGHT ? model.rightLeg : model.leftLeg;
        float stance = Math.max(p.stance(), Math.max(crouch, Math.min(burst, 1)));
        leg.xRot = Mth.lerp(stance, leg.xRot, -lean + (arm == HumanoidArm.RIGHT ? -.12F : .1F) * crouch);
        leg.yRot = Mth.lerp(stance, leg.yRot, .08F * out);
        leg.zRot = Mth.lerp(stance, leg.zRot, (.2F + .06F * burst) * out);
        // Head: glaring forward while hunched, thrown back screaming on the release.
        model.head.xRot = Mth.lerp(Math.min(1, crouch + burst), model.head.xRot, -lean * .85F + .08F * crouch - .32F * burst);
        model.head.yRot = Mth.lerp(Math.min(1, crouch + burst), model.head.yRot, 0);
    }

    // ------------------------------------------------------------------ continuous channel sound
    static final class LoopSound extends AbstractTickableSoundInstance {
        private final LivingEntity entity; private final Cast cast;
        LoopSound(LivingEntity entity, Cast cast) {
            super(LactoblastSounds.loop(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.entity = entity; this.cast = cast; looping = true; delay = 0; volume = 1F; pitch = 1.15F;
            x = entity.getX(); y = entity.getY() + 1; z = entity.getZ();
        }
        @Override public void tick() {
            if (entity.isRemoved() || !cast.firing(AbilityClient.now()) || CASTS.get(cast.entity) != cast) { finish(); return; }
            x = entity.getX(); y = entity.getY() + 1; z = entity.getZ();
        }
        void finish() { stop(); }
    }

    // ------------------------------------------------------------------ HUD
    /** Whether the Kannodi card is on screen (other character cards stack above it). */
    public static boolean cardVisible() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.KANNODI)) return true;
        return cooldown > 0 || locked();
    }
    /** Whether the CheemsFroger card is on screen. */
    public static boolean cheemsCardVisible() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.CHEEMS)) return true;
        return AbilityClient.cooldown > 0 || AbilityClient.casting > 0;
    }
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof RolesRadialScreen) return;
        LactosilClient.render(g, width, height);
        int pieces = 0, cheems = 0;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.KANNODI)) pieces++;
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.CHEEMS)) cheems++;
        }
        if (pieces == 0 && cooldown <= 0 && !locked()) return;
        int w = 158, h = 32;
        float scale = Mth.clamp(width / 640F, .6F, .85F);
        // Stack above the CheemsFroger card when that one is visible too.
        boolean cheemsCard = cheems > 0 || AbilityClient.cooldown > 0 || AbilityClient.casting > 0;
        float lift = cheemsCard ? (h * scale + 4) : 0;
        g.pose().pushPose();
        g.pose().translate(width - 6 - w * scale, height - 6 - h * scale - lift, 0); g.pose().scale(scale, scale, 1);
        card(g, mc.font, w, h, pieces);
        g.pose().popPose();
    }
    private static void card(GuiGraphics g, net.minecraft.client.gui.Font font, int w, int h, int pieces) {
        String text; float progress; int color;
        if (phase == LactoblastAbility.Phase.CHARGING.ordinal() && phaseRemaining > 0) {
            color = ModerationUi.GOLD; text = "Preparando · " + seconds(phaseRemaining);
            progress = 1 - phaseRemaining / (float)LactoblastBalance.CHARGE_TICKS;
        } else if (phase == LactoblastAbility.Phase.FIRING.ordinal() && phaseRemaining > 0) {
            color = 0xFFF6D8; text = "Disparando · " + seconds(phaseRemaining);
            progress = phaseRemaining / (float)LactoblastBalance.FIRE_TICKS;
        } else if (cooldown > 0) {
            color = 0x7A6A48; text = "Recarga · " + ((cooldown + 19) / 20) + " s";
            progress = 1 - cooldown / (float)cooldownTotal;
        } else if (pieces < 4 || !serverFullSet) {
            color = 0x58695D; text = "Conjunto incompleto"; progress = pieces / 4F;
        } else if (AbilityClient.muted > 0 || AbilityClient.timeout > 0) {
            color = ModerationUi.RED; text = AbilityClient.muted > 0 ? "Bloqueada · MUTE" : "Bloqueada · TIMEOUT"; progress = 0;
        } else if (LactosilClient.evolved()) {
            color = 0xFFF6D8; text = "¡EVOLUCIONÓ! [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "]"; progress = 1;
        } else if (LactosilClient.aiming()) {
            color = ModerationUi.GOLD; text = "Elige un objetivo"; progress = 1;
        } else {
            color = ModerationUi.GOLD; text = "Disponible [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "]"; progress = 1;
        }
        // Lactosil until the Clavos de la Venganza reserve fills; then it has evolved into Lactoblast (gold, pulsing).
        boolean evolved = LactosilClient.evolved() || phase == LactoblastAbility.Phase.CHARGING.ordinal() || phase == LactoblastAbility.Phase.FIRING.ordinal();
        String title = evolved ? "LACTOBLAST MK-IV" : "LACTOSIL";
        if (evolved && LactosilClient.evolved()) {
            float pulse = .5F + .5F * Mth.sin(AbilityClient.now() * .3F);
            color = pulse > .5F ? 0xFFF6D8 : ModerationUi.GOLD;
        }
        ModerationUi.panel(g, 0, 0, w, h, color, 1);
        CharacterIcons.cow(g, 4, 5, 22);
        g.drawString(font, title, 30, 4, evolved ? 0xFFF6D8 : ModerationUi.GOLD, false);
        for (int i = 0; i < 4; i++) g.fill(w - 24 + i * 5, 6, w - 21 + i * 5, 9, i < pieces ? 0xFFF8D86C : 0xFF3F4A42);
        g.drawString(font, font.plainSubstrByWidth(text, w - 36), 30, 15, ModerationUi.TEXT, false);
        g.fill(30, 26, w - 6, 28, 0xFF344138);
        g.fill(30, 26, 30 + (int)((w - 36) * Mth.clamp(progress, 0, 1)), 28, 0xFF000000 | color);
    }
    private static String seconds(int ticks) { return String.format(Locale.ROOT, "%.1f s", ticks / 20F); }
}
