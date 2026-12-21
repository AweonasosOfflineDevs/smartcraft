package net.smartgo.smartcraft.client.ability;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.ExioBalance;
import net.smartgo.smartcraft.network.AbilityNetwork;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Exio's piece passives, client side: V (shared with Kannodi's nails: only one set is worn at a time) asks for the
 * guard; the second jump in the air asks for the flip (moved at once here, confirmed by the server); the flip spins
 * the body twice forward (third person, for everyone who sees him); the guard and the parry glow. The server decides
 * everything.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class ExioPassivesClient {
    private ExioPassivesClient() {}
    /** Entity id -> game time its flip / guard started and how long it lasts. */
    private record Timed(long start, int ticks) {}
    private static final Map<Integer, Timed> FLIPS = new HashMap<>(), GUARDS = new HashMap<>();
    private record Parry(Vec3 at, long start) {}
    private static final List<Parry> PARRIES = new ArrayList<>();
    private static final Set<Integer> SPUN = new HashSet<>();
    private static boolean jumpWas, airFlipUsed;

    static boolean wears(Player player, EquipmentSlot slot) { return player != null && CharacterAbilities.wears(player, slot, CharacterAbilities.EXIO); }
    /** Exio's gauge is shown (chest, legs or feet). */
    static boolean wearsAny(Player player) { return wears(player, EquipmentSlot.CHEST) || wears(player, EquipmentSlot.LEGS) || wears(player, EquipmentSlot.FEET); }

    // ------------------------------------------------------------------ input
    /** V with the Exio chestplate. */
    public static void parryKey() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (ExioClient.parry >= ExioBalance.PARRY_CHARGE && ExioClient.guard <= 0) AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioParry());
        else AbilityClient.sound(SoundEvents.UI_BUTTON_CLICK, .2F, .6F);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.level == null) { FLIPS.clear(); GUARDS.clear(); PARRIES.clear(); return; }
        long now = AbilityClient.now();
        FLIPS.values().removeIf(f -> now - f.start > f.ticks + 2);
        GUARDS.values().removeIf(g -> now - g.start > g.ticks);
        PARRIES.removeIf(p -> now - p.start > 14);
        // The second jump, in the air.
        boolean jump = mc.options.keyJump.isDown();
        if (player.onGround() || player.isInWater()) airFlipUsed = false;
        if (jump && !jumpWas && mc.screen == null && !player.onGround() && wears(player, EquipmentSlot.FEET) && !airFlipUsed && ExioClient.flipCooldown <= 0
                && !player.getAbilities().flying && !player.isInWater() && !player.onClimbable() && !player.isPassenger() && !player.isFallFlying() && player.isAlive()) {
            airFlipUsed = true;
            Vec3 look = player.getLookAngle(), dir = new Vec3(look.x, 0, look.z);
            if (dir.lengthSqr() > 1.0E-4) {
                dir = dir.normalize();
                player.setDeltaMovement(dir.x * ExioBalance.FLIP_SPEED, ExioBalance.FLIP_LIFT, dir.z * ExioBalance.FLIP_SPEED);
            }
            ExioClient.flipCooldown = ExioBalance.FLIP_COOLDOWN_TICKS;
            FLIPS.put(player.getId(), new Timed(now, ExioBalance.FLIP_ANIMATION_TICKS));
            AbilityNetwork.CHANNEL.sendToServer(new AbilityNetwork.ExioFlip());
        }
        jumpWas = jump;
    }
    public static void fx(AbilityNetwork.ExioFx fx) {
        long now = AbilityClient.now();
        var player = Minecraft.getInstance().player;
        switch (fx.kind()) {
            case AbilityNetwork.EXIO_FX_FLIP -> { if (player == null || fx.entity() != player.getId() || !FLIPS.containsKey(fx.entity())) FLIPS.put(fx.entity(), new Timed(now, (int)fx.normal())); }
            case AbilityNetwork.EXIO_FX_PARRY_STANCE -> GUARDS.put(fx.entity(), new Timed(now, (int)fx.normal()));
            case AbilityNetwork.EXIO_FX_PARRY -> { GUARDS.remove(fx.entity()); PARRIES.add(new Parry(new Vec3(fx.x(), fx.y(), fx.z()), now)); }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ the flip: two turns forward around the waist
    @SubscribeEvent public static void before(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        Timed flip = FLIPS.get(player.getId());
        if (flip == null) return;
        float t = AbilityClient.now() + event.getPartialTick() - flip.start, k = Mth.clamp(t / flip.ticks, 0, 1);
        if (k >= 1) return;
        float eased = 1 - (1 - k) * (1 - k);
        float yaw = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        float half = player.getBbHeight() / 2;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, half, 0);
        // Axis = his left-right line: the head goes forward and down (a front flip), twice.
        pose.mulPose(new Quaternionf().rotateAxis(eased * Mth.TWO_PI * 2, Mth.cos(yaw), 0, Mth.sin(yaw)));
        pose.translate(0, -half, 0);
        SPUN.add(player.getId());
    }
    @SubscribeEvent public static void after(RenderPlayerEvent.Post event) {
        if (SPUN.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    // ------------------------------------------------------------------ world: the guard and the parry
    static boolean drawsWorld() { return !GUARDS.isEmpty() || !PARRIES.isEmpty(); }
    static void world(VertexConsumer glow, Matrix4f m, PoseStack pose, Quaternionf facing, Vec3 camera, float partial, float time) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (var entry : GUARDS.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity e)) continue;
            float left = 1 - Mth.clamp((time - entry.getValue().start) / entry.getValue().ticks, 0, 1), pulse = .7F + .3F * Mth.sin(time * .6F);
            Vec3 c = e.getPosition(partial);
            // On guard: a steel ring at the feet and one at the chest, turning; they shrink as the guard runs out.
            PulgaRenderer.ring(glow, m, c.add(0, .06, 0), .9F, .08F, 0, ExioClient.WHITE, .7F * pulse);
            PulgaRenderer.ring(glow, m, c.add(0, e.getBbHeight() * .55, 0), .5F + .3F * left, .05F, 0, ExioClient.CYAN, .8F * pulse);
        }
        for (Parry p : PARRIES) {
            float k = Mth.clamp((time - p.start) / 12F, 0, 1), fade = (1 - k) * (1 - k);
            PulgaRenderer.disc(glow, pose, facing, p.at, .4F + 1.8F * k, ExioClient.WHITE, .95F * fade);
            PulgaRenderer.disc(glow, pose, facing, p.at, .3F + 1.1F * k, ExioClient.CYAN, .7F * fade);
            PulgaRenderer.ring(glow, m, p.at, .3F + 1.4F * k, .06F, 0, ExioClient.ROSE, .8F * fade);
        }
    }

    // ------------------------------------------------------------------ gauge right of the hotbar (like Kannodi's nails)
    private static final int GOLD = 0xFFD45A;
    /**
     * Chest: the parry reserve (damage taken / 30), "¡LISTO! [N]" when full, the guard's seconds while on guard.
     * Above it, legs: the combo (x3 +15 %) with a bar running out; feet: the flip dot (green ready, grey with seconds).
     */
    static void gauge(net.minecraft.client.gui.GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || mc.screen instanceof ExioChallengeScreen) return;
        boolean chest = wears(player, EquipmentSlot.CHEST), legs = wears(player, EquipmentSlot.LEGS), feet = wears(player, EquipmentSlot.FEET);
        if (!chest && !legs && !feet) return;
        var font = mc.font;
        float time = AbilityClient.now() + partial;
        int x = width / 2 + 98, y = height - 23, w = 92, h = 21;
        float charge = ExioClient.parry, max = ExioBalance.PARRY_CHARGE;
        boolean guarding = ExioClient.guard > 0, full = charge >= max;
        float flash = full && !guarding ? .5F + .5F * Mth.sin(time * .5F) : 0;
        ModerationUi.panel(g, x, y, w, h, guarding ? ExioClient.WHITE : full ? GOLD : ExioClient.CYAN, 1);
        if (chest) {
            // Shield icon.
            int ix = x + 4, iy = y + 4;
            g.fill(ix, iy, ix + 8, iy + 6, 0xFF9FE9F7); g.fill(ix + 1, iy + 6, ix + 7, iy + 8, 0xFF9FE9F7); g.fill(ix + 2, iy + 8, ix + 6, iy + 10, 0xFF9FE9F7);
            g.fill(ix + 3, iy + 1, ix + 5, iy + 8, 0xFF2B6F80);
            int bx = x + 15, bw = w - 20;
            float k = guarding ? ExioClient.guard / (float)ExioBalance.PARRY_TICKS : Mth.clamp(charge / max, 0, 1);
            g.fill(bx, y + 5, bx + bw, y + 9, 0xFF22303A);
            g.fill(bx, y + 5, bx + (int)(bw * k), y + 9, guarding ? 0xFF000000 | ExioClient.WHITE : full ? ModerationUi.alpha(GOLD, .7F + .3F * flash) : 0xFF000000 | ExioClient.CYAN);
            String text = guarding ? String.format(java.util.Locale.ROOT, "¡GUARDIA! %.1f s", ExioClient.guard / 20F)
                    : full ? "¡LISTO! [" + KannodiPassivesClient.NAILS_KEY.getTranslatedKeyMessage().getString() + "]"
                    : Math.round(charge) + " / " + Math.round(max);
            int color = guarding ? 0xFF000000 | ExioClient.WHITE : full ? ModerationUi.alpha(GOLD, .75F + .25F * flash) : ModerationUi.TEXT;
            g.drawString(font, font.plainSubstrByWidth(text, bw - (legs && ExioClient.combo > 0 ? 26 : 0)), bx, y + 11, color, false);
        }
        if (legs && ExioClient.combo > 0) {
            // Combo: "x3" in rose at the right, with a thin bar for the 3 s it has left.
            String c = "x" + ExioClient.combo;
            float pop = 1 + .15F * Mth.clamp(1 - (ExioBalance.COMBO_RESET_TICKS - ExioClient.comboLeft) / 4F, 0, 1);
            g.pose().pushPose(); g.pose().translate(x + w - 12 - font.width(c) * pop / 2, y + 11, 0); g.pose().scale(pop, pop, 1);
            g.drawString(font, c, -font.width(c) / 2, 0, 0xFF000000 | ExioClient.ROSE, false);
            g.pose().popPose();
            int cw = 20, cx = x + w - 24;
            g.fill(cx, y + 19, cx + cw, y + 20, 0xFF3A2A33);
            g.fill(cx, y + 19, cx + (int)(cw * Mth.clamp((ExioClient.comboLeft - partial) / ExioBalance.COMBO_RESET_TICKS, 0, 1)), y + 20, 0xFF000000 | ExioClient.ROSE);
        }
        if (feet) {
            // Flip: green = ready, grey with seconds = cooldown.
            boolean ready = ExioClient.flipCooldown <= 0;
            g.fill(x + w - 7, y + 2, x + w - 3, y + 6, ready ? 0xFF7CF07C : 0xFF59616B);
            if (!ready) {
                String cd = (ExioClient.flipCooldown + 19) / 20 + "";
                g.pose().pushPose(); g.pose().translate(x + w - 8 - font.width(cd) * .6F, y + 1.5F, 0); g.pose().scale(.6F, .6F, 1);
                g.drawString(font, cd, 0, 0, 0xFF9CA89D, false); g.pose().popPose();
            }
        }
    }
}
