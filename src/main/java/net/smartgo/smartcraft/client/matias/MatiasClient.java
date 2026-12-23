package net.smartgo.smartcraft.client.matias;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.math.Axis;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.ability.matias.MatiasBalance;
import net.smartgo.smartcraft.ability.matias.MatiasCopies;
import net.smartgo.smartcraft.ability.matias.MatiasData;
import net.smartgo.smartcraft.ability.matias.MatiasNetwork;
import net.smartgo.smartcraft.ability.matias.MatiasNetwork.Action;
import net.smartgo.smartcraft.ability.matias.MatiasNetwork.Kind;
import net.smartgo.smartcraft.client.ability.*;

/**
 * Matiasmanco on the client: his state as the server sent it; the keys (J tap = book, or use the open book's ability;
 * J held 2 s = open or close the book; N = Offlinepedia; Shift+S+Space = Paso fantasma); his two cards (the book next
 * to the hotbar, the ultimate on the right, like Kannodi's); the book in his hand and the locked hotbar while it is
 * open; climbing for Trepadora; and the Paso fantasma's back flip for every player who does it.
 *
 * <p>A borrowed character ultimate (Exio, Franco, Kannodi, CheemsFroger) runs with its own client code: while it
 * needs the keys, J goes to it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, value = Dist.CLIENT)
public final class MatiasClient {
    private MatiasClient() {}
    private static final String M = MatiasBalance.CHARACTER;
    static final ResourceLocation GUI = ResourceLocation.fromNamespaceAndPath(SmartCraft.MOD_ID, "textures/gui/matias_encyclopedia.png");
    static CompoundTag data = new CompoundTag();
    private static long offset;
    private static int holdTicks, lockedSlot = -1;
    private static boolean consumed, jumpBefore, wasOpen;
    private static final Map<Integer, Long> DASHES = new HashMap<>();
    private static final Set<Integer> POSED = new HashSet<>();

    public static void sync(CompoundTag tag) {
        data = tag;
        var mc = Minecraft.getInstance();
        if (mc.level != null) offset = tag.getLong("now") - mc.level.getGameTime();
        if (mc.player != null) {
            Set<String> pieces = new HashSet<>();
            var kits = tag.getCompound("kits");
            for (String k : kits.getAllKeys()) pieces.addAll(MatiasData.strings(kits.getCompound(k).getList("pieces", Tag.TAG_STRING)));
            MatiasCopies.clientPieces(mc.player.getUUID(), pieces);
        }
    }
    public static void dashed(int entity) {
        var mc = Minecraft.getInstance();
        if (mc.level != null) DASHES.put(entity, mc.level.getGameTime());
    }
    static long now() { var mc = Minecraft.getInstance(); return mc.level == null ? 0 : mc.level.getGameTime() + offset; }
    static void send(Kind kind, String arg) { MatiasNetwork.send(new Action(kind, arg, -1)); }
    static String time(long ticks) { long s = Math.max(0, (ticks + 19) / 20); return s / 60 + ":" + String.format("%02d", s % 60); }
    static Component name(String json) {
        try { var c = Component.Serializer.fromJson(json); return c == null ? Component.literal("?") : c; } catch (RuntimeException e) { return Component.literal("?"); }
    }
    static boolean bookOpen() { return !data.getString("ultId").isEmpty() && data.getLong("ultEnd") > now(); }
    static CompoundTag stolen(String id) {
        for (Tag t : data.getList("stolen", Tag.TAG_COMPOUND)) if (((CompoundTag) t).getString("id").equals(id)) return (CompoundTag) t;
        return null;
    }
    /** The chosen ability's entry: stolen, or still observed (temporary). */
    static CompoundTag chosen() {
        String id = data.getString("active");
        if (id.isEmpty()) return null;
        var s = stolen(id);
        if (s != null) return s;
        var o = data.getCompound("observed");
        return o.contains(id) && o.getCompound(id).getLong("end") > now() ? o.getCompound(id) : null;
    }
    private static boolean flag(String flag) {
        var kits = data.getCompound("kits");
        long now = now();
        for (String k : kits.getAllKeys()) {
            var kit = kits.getCompound(k);
            if (kit.getLong("end") > now && MatiasData.strings(kit.getList("flags", Tag.TAG_STRING)).contains(flag)) return true;
        }
        return false;
    }
    private static boolean borrowed() { return bookOpen() && data.getString("ultId").startsWith("player:") && !data.getString("ultId").equals("player:" + M); }

    /** J belongs to Matiasmanco while his full set is worn, unless a borrowed character ultimate is running. */
    public static boolean handlesKey() {
        var p = Minecraft.getInstance().player;
        if (p == null || !CharacterAbilities.worn(p, EquipmentSlot.HEAD, M) || !CharacterAbilities.fullSet(p, M)) return false;
        return !(borrowed() && AbilityClient.borrowedBusy());
    }
    /** N with his helmet (Habilidades) or pants (Criaturas): the Offlinepedia. True if it took the key. */
    public static boolean encyclopediaKey() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        boolean head = CharacterAbilities.wears(mc.player, EquipmentSlot.HEAD, M), legs = CharacterAbilities.wears(mc.player, EquipmentSlot.LEGS, M);
        if (!head && !legs) return false;
        mc.setScreen(new MatiasEncyclopediaScreen(head, legs));
        return true;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { data = new CompoundTag(); holdTicks = 0; DASHES.clear(); wasOpen = false; lockedSlot = -1; return; }
        long t = mc.level.getGameTime();
        DASHES.values().removeIf(at -> t - at > MatiasBalance.DASH_ANIMATION + 2);
        // the book comes to his hand / is put away
        boolean open = bookOpen();
        if (open && !wasOpen) { lockedSlot = mc.player.getInventory().selected; AbilityClient.sound(SoundEvents.BOOK_PAGE_TURN, .7F, .8F); }
        if (!open && wasOpen) { lockedSlot = -1; AbilityClient.sound(SoundEvents.BOOK_PUT, .7F, .9F); }
        wasOpen = open;
        // the hotbar cannot be used while the book is open
        if (open) {
            for (var key : mc.options.keyHotbarSlots) while (key.consumeClick()) {}
            while (mc.options.keySwapOffhand.consumeClick()) {}
            while (mc.options.keyDrop.consumeClick()) {}
            if (lockedSlot >= 0) mc.player.getInventory().selected = lockedSlot;
        }
        // Paso fantasma: Shift + S + Space
        boolean jump = mc.options.keyJump.isDown();
        if (jump && !jumpBefore && mc.screen == null && mc.options.keyShift.isDown() && mc.options.keyDown.isDown()
                && CharacterAbilities.wears(mc.player, EquipmentSlot.FEET, M)) send(Kind.DASH, "");
        jumpBefore = jump;
        // Trepadora: walking into a wall climbs it
        if (flag(MatiasCopies.CLIMB) && mc.player.horizontalCollision && !mc.player.isShiftKeyDown()) {
            var v = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(v.x, Math.max(v.y, 0.2), v.z);
            mc.player.fallDistance = 0;
        }
        // J: tap = book (or use the open book's ability); held 2 s = open or close the book
        if (!handlesKey()) { holdTicks = 0; return; }
        boolean held = AbilityClient.keyHeld() && mc.screen == null && mc.isWindowActive();
        // The opening film: J does nothing, and the press that opened the book does not count after it either.
        if (MatiasUltCinematic.posing(mc.player.getId())) { consumed = true; holdTicks = held ? 1 : 0; return; }
        if (held) {
            if (holdTicks == 0) consumed = false;
            holdTicks++;
            if (!consumed && holdTicks >= MatiasBalance.ULT_HOLD) { consumed = true; send(Kind.HOLD, ""); }
        } else if (holdTicks > 0) {
            if (!consumed) {
                if (!open) send(Kind.THROW, "");
                else if (data.getString("ultId").equals("player:cheemsfroger")) {
                    // CheemsFroger's own Abuso de roles: his radial, as he uses it
                    if (AbilityClient.ready()) { mc.setScreen(new RolesRadialScreen()); AbilityClient.sound(SoundEvents.BOOK_PAGE_TURN, .3F, 1.3F); }
                } else send(Kind.USE, "");
            }
            holdTicks = 0;
        }
    }
    /** The open book takes his hands: no item, block or tool use; a weapon in hand cannot attack (fists can). */
    @SubscribeEvent
    public static void hands(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !bookOpen() || mc.screen != null) return;
        if (event.isUseItem() || event.isPickBlock() || event.isAttack() && (!mc.player.getMainHandItem().isEmpty() || MatiasUltCinematic.posing(mc.player.getId()))) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }
    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && bookOpen()) event.setCanceled(true);
    }

    /**
     * He walks, jumps and sneaks while he reads the Offlinepedia (N): a screen turns the game's keys off, so they are
     * read from the keyboard here. First of all listeners, so whatever holds him still (a grab, a freeze) still does.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void walkReading(MovementInputUpdateEvent event) {
        var mc = Minecraft.getInstance();
        if (!(mc.screen instanceof MatiasEncyclopediaScreen) || !(event.getEntity() instanceof net.minecraft.client.player.LocalPlayer p) || p != mc.player) return;
        var in = event.getInput();
        var o = mc.options;
        in.up = down(o.keyUp); in.down = down(o.keyDown); in.left = down(o.keyLeft); in.right = down(o.keyRight);
        in.jumping = down(o.keyJump); in.shiftKeyDown = down(o.keyShift);
        float slow = p.isMovingSlowly() ? Mth.clamp(0.3F + EnchantmentHelper.getSneakingSpeedBonus(p), 0, 1) : 1;
        in.forwardImpulse = ((in.up ? 1 : 0) - (in.down ? 1 : 0)) * slow;
        in.leftImpulse = ((in.left ? 1 : 0) - (in.right ? 1 : 0)) * slow;
    }
    private static boolean down(net.minecraft.client.KeyMapping mapping) {
        var mc = Minecraft.getInstance();
        var key = mapping.getKey();
        if (!mc.isWindowActive() || key.getValue() < 0) return false;
        long window = mc.getWindow().getWindow();
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            case SCANCODE -> false;
        };
    }

    // ---------------------------------------------------------------- the hotbar (the book in his hands: MatiasBookHeld)
    /** The hotbar is dimmed and marked while the book is open. */
    @SubscribeEvent
    public static void hotbar(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id()) || !bookOpen()) return;
        var mc = Minecraft.getInstance();
        var g = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth(), h = event.getWindow().getGuiScaledHeight();
        int x = w / 2 - 91, y = h - 22;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + 182, y + 22, 0xB01A0D2B);
        String text = "Offlinepedia abierta";
        g.drawString(mc.font, text, w / 2 - mc.font.width(text) / 2, y + 7, 0xFFD9B8FF, true);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- the back flip
    @SubscribeEvent
    public static void pose(RenderPlayerEvent.Pre event) {
        var mc = Minecraft.getInstance();
        Long at = DASHES.get(event.getEntity().getId());
        if (at == null || mc.level == null) return;
        float progress = (mc.level.getGameTime() - at + event.getPartialTick()) / MatiasBalance.DASH_ANIMATION;
        if (progress < 0 || progress >= 1) return;
        var pose = event.getPoseStack();
        pose.pushPose();
        POSED.add(event.getEntity().getId());
        float body = event.getEntity().yBodyRot;
        float half = event.getEntity().getBbHeight() / 2;
        float eased = 1 - (1 - progress) * (1 - progress);
        pose.translate(0, half, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-body));
        pose.mulPose(Axis.XP.rotationDegrees(-360 * eased));
        pose.mulPose(Axis.YP.rotationDegrees(body));
        pose.translate(0, -half, 0);
    }
    @SubscribeEvent
    public static void unpose(RenderPlayerEvent.Post event) {
        if (POSED.remove(event.getEntity().getId())) event.getPoseStack().popPose();
    }

    // ---------------------------------------------------------------- the cards
    // N (Ver libro) right of the hotbar; J (A Offliner's Secret) bottom right, stacked above the other characters'
    // cards; with the book open on a creature's ability, that ability's own card above it (a character's ability shows
    // that character's own card, which comes with his borrowed set).
    private static final int PURPLE = 0xB07CFF, VIOLET = 0x7A4FC0, GREY = 0x58695D, WHITE = 0xFFE8EDD8;
    static void render(GuiGraphics g, float partial, int width, int height) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        int pieces = 0;
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            if (CharacterAbilities.worn(mc.player, slot, M)) pieces++;
        long now = now();
        var font = mc.font;
        boolean full = pieces == 4, open = bookOpen();
        float scale = Mth.clamp(width / 640F, .6F, .85F);
        float step = 32 * scale + 4;
        int stacked = 0;
        if (CharacterAbilities.worn(mc.player, EquipmentSlot.HEAD, M) || CharacterAbilities.worn(mc.player, EquipmentSlot.LEGS, M)) bookCard(g, font, width, height);
        if (pieces > 0) {
            ultimateCard(g, font, width, height, scale, full, open, pieces, now);
            stacked = 1;
            if (open && !data.getString("ultId").startsWith("player:")) { abilityCard(g, font, width, height, scale, now); stacked = 2; }
        }
        // timed effects (Integración, a stolen buff, a borrowed armor) above the cards
        List<String> lines = new ArrayList<>();
        var kits = data.getCompound("kits");
        for (String k : kits.getAllKeys()) {
            var kit = kits.getCompound(k);
            long left = kit.getLong("end") - now;
            if (left <= 0) continue;
            String what = k.equals(MatiasCopies.INTEGRATION) ? "Integración: " : k.equals(MatiasCopies.ULTIMATE) ? "Pechera (libro): " : "";
            lines.add(what + name(kit.getString("name")).getString() + " " + time(left));
        }
        float y = height - 6 - (cardsBelow() + stacked) * step - 10;
        for (String l : lines) {
            g.drawString(font, l, width - 8 - font.width(l), (int) y, 0xFFD9B8FF, true);
            y -= 10;
        }
    }
    private static int cardsBelow() {
        return (KannodiClient.cheemsCardVisible() ? 1 : 0) + (KannodiClient.cardVisible() ? 1 : 0) + (PulgaClient.cardVisible() ? 1 : 0) + (ExioClient.cardVisible() ? 1 : 0);
    }
    private static String key(net.minecraft.client.KeyMapping k) { return k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT); }
    /** N: Ver libro, right of the hotbar (further right when Kannodi's or Exio's gauge is there). */
    private static void bookCard(GuiGraphics g, Font font, int width, int height) {
        var mc = Minecraft.getInstance();
        boolean taken = false;
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.CHEST})
            if (CharacterAbilities.wears(mc.player, slot, CharacterAbilities.KANNODI) || CharacterAbilities.wears(mc.player, slot, CharacterAbilities.EXIO)) taken = true;
        int x = width / 2 + 98 + (taken ? 96 : 0), y = height - 23, w = 92, h = 21;
        ModerationUi.panel(g, x, y, w, h, PURPLE, 1);
        g.blit(GUI, x + 3, y + 3, 15, 15, 780, 170, 24, 24, 1024, 512);
        g.drawString(font, "Ver Libro", x + 21, y + 2, 0xFF000000 | PURPLE, true);
        g.drawString(font, "Presiona " + key(KannodiPassivesClient.NAILS_KEY), x + 21, y + 11, WHITE, true);
    }
    /** J: A Offliner's Secret, bottom right. */
    private static void ultimateCard(GuiGraphics g, Font font, int width, int height, float scale, boolean full, boolean open, int pieces, long now) {
        int w = 158, h = 32;
        float y = height - 6 - h * scale - cardsBelow() * (h * scale + 4);
        // Worded like Franco's La Pulga card.
        String text; float progress; int color;
        String key = AbilityClient.KEY.getTranslatedKeyMessage().getString();
        long ready = data.getLong("ultReady") - now;
        if (open) {
            long left = data.getLong("ultEnd") - now;
            text = "Libro abierto · " + time(left);
            progress = holdTicks > 4 && !consumed ? holdTicks / (float) MatiasBalance.ULT_HOLD : left / (float) MatiasBalance.ULT_TICKS; color = PURPLE;
        } else if (ready > 0) { text = "Recarga · " + (ready + 19) / 20 + " s"; progress = 1 - ready / (float) MatiasBalance.ULT_COOLDOWN; color = 0x5A4A70; }
        else if (!full) { text = "Conjunto incompleto"; progress = pieces / 4F; color = GREY; }
        else { text = "Disponible [" + key + "]"; progress = holdTicks > 4 && !consumed ? holdTicks / (float) MatiasBalance.ULT_HOLD : 1; color = PURPLE; }
        g.pose().pushPose();
        g.pose().translate(width - 6 - w * scale, y, 0);
        g.pose().scale(scale, scale, 1);
        ModerationUi.panel(g, 0, 0, w, h, color, 1);
        g.blit(GUI, 4, 5, 22, 22, 780, 170, 24, 24, 1024, 512);
        // The title is long: shrunk to fit the card if it has to (no piece dots, they would sit on it).
        String title = "A OFFLINER'S SECRET";
        float fit = Math.min(1, (w - 36) / (float) font.width(title));
        g.pose().pushPose();
        g.pose().translate(30, 4 + (1 - fit) * 4, 0);
        g.pose().scale(fit, fit, 1);
        g.drawString(font, title, 0, 0, 0xFF000000 | PURPLE, false);
        g.pose().popPose();
        g.drawString(font, font.plainSubstrByWidth(text, w - 36), 30, 15, ModerationUi.TEXT, false);
        g.fill(30, 26, w - 6, 28, 0xFF344138);
        g.fill(30, 26, 30 + (int) ((w - 36) * Mth.clamp(progress, 0, 1)), 28, 0xFF000000 | color);
        g.pose().popPose();
    }
    /** The open book's creature ability: its spawn egg, its name, its recharge. */
    private static void abilityCard(GuiGraphics g, Font font, int width, int height, float scale, long now) {
        int w = 158, h = 32;
        float y = height - 6 - h * scale - (cardsBelow() + 1) * (h * scale + 4);
        String id = data.getString("ultId");
        var meta = data.getCompound("ultMeta");
        long r = data.getCompound("recharge").getLong(id) - now;
        int total = Math.max(1, meta.getInt("recharge"));
        boolean ready = r <= 0;
        int color = ready ? PURPLE : VIOLET;
        String text = ready ? "Disponible [" + AbilityClient.KEY.getTranslatedKeyMessage().getString() + "]" : "Recarga · " + (r + 19) / 20 + " s";
        float progress = ready ? 1 : 1 - r / (float) total;
        g.pose().pushPose();
        g.pose().translate(width - 6 - w * scale, y, 0);
        g.pose().scale(scale, scale, 1);
        ModerationUi.panel(g, 0, 0, w, h, color, 1);
        ItemStack egg = egg(id);
        if (egg.isEmpty()) g.blit(GUI, 4, 5, 22, 22, 780, 170, 24, 24, 1024, 512);
        else {
            g.pose().pushPose(); g.pose().translate(5, 6, 0); g.pose().scale(1.25F, 1.25F, 1);
            g.renderItem(egg, 0, 0);
            g.pose().popPose();
        }
        g.drawString(font, font.plainSubstrByWidth(name(meta.getString("name")).getString(), w - 36), 30, 4, 0xFF000000 | color, true);
        g.drawString(font, text, 30, 15, WHITE, true);
        g.fill(30, 26, w - 6, 28, 0xFF344138);
        g.fill(30, 26, 30 + (int) ((w - 36) * Mth.clamp(progress, 0, 1)), 28, 0xFF000000 | color);
        g.pose().popPose();
    }
    private static ItemStack egg(String id) {
        var key = ResourceLocation.tryParse(id);
        var type = key == null ? null : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(key);
        var egg = type == null ? null : net.minecraftforge.common.ForgeSpawnEggItem.fromEntityType(type);
        return egg == null ? ItemStack.EMPTY : new ItemStack(egg);
    }

    @Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MatiasClientRegistration {
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("matiasmanco", (gui, g, partial, width, height) -> render(g, partial, width, height));
        }
    }
}
