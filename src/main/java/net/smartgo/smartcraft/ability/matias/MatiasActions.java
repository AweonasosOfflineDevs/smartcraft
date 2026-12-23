package net.smartgo.smartcraft.ability.matias;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.AdministrativeEffects;
import net.smartgo.smartcraft.ability.CharacterAbilities;
import net.smartgo.smartcraft.entity.MatiasBook;
import net.smartgo.smartcraft.entity.ModEntities;

/**
 * Everything Matiasmanco asks the server to do, checked here. J tap: throw the book (8 damage, no recharge; touching
 * the owner of an observed ability steals it). J held 2 s: open the book with the chosen stolen ability for 3 minutes
 * (J tap then uses it; holding again closes it early); while it is open his hands hold the book: no tools or items.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasActions {
    private MatiasActions() {}
    private static final String M = MatiasBalance.CHARACTER;
    private static final Map<UUID, Long> LAST_DASH = new HashMap<>();
    /** The book each player has in the air: one at a time, he throws again once it is back. */
    private static final Map<UUID, MatiasBook> FLYING = new HashMap<>();

    static boolean piece(ServerPlayer p, EquipmentSlot slot) { return CharacterAbilities.wears(p, slot, M); }
    static boolean set(ServerPlayer p) { return CharacterAbilities.fullSet(p, M); }
    private static void say(ServerPlayer p, String text, ChatFormatting color) { p.displayClientMessage(Component.literal(text).withStyle(color), true); }

    public static void handle(ServerPlayer p, MatiasNetwork.Action a) {
        if (!p.isAlive() || p.isSpectator()) return;
        long now = CharacterAbilities.now(p);
        // During the opening film he only turns pages.
        if (a.kind() != MatiasNetwork.Kind.SELECT && MatiasOpening.active(p)) return;
        switch (a.kind()) {
            case DASH -> dash(p, now);
            case SELECT -> {
                if (!MatiasData.hasStolen(p, a.arg()) && !MatiasData.observing(p, a.arg(), now)) return;
                // Book open: it turns to that ability now (each keeps its own recharge, so an unused one is ready).
                if (MatiasData.bookOpen(p)) { if (!a.arg().equals(MatiasData.ultId(p))) turnTo(p, a.arg(), now); return; }
                MatiasData.selected(p, a.arg());
                MatiasNetwork.sync(p);
            }
            case THROW -> { if (!MatiasData.bookOpen(p)) throwBook(p); }
            case USE -> use(p, now);
            case HOLD -> { if (MatiasData.bookOpen(p)) close(p, now, true); else open(p, now); }
        }
    }

    // ---------------------------------------------------------------- Paso fantasma
    private static void dash(ServerPlayer p, long now) {
        if (!piece(p, EquipmentSlot.FEET) || p.isPassenger() || p.getAbilities().flying || AdministrativeEffects.blocksSpecial(p)) return;
        Long last = LAST_DASH.get(p.getUUID());
        if (last != null && now - last < MatiasBalance.DASH_GAP) return;
        LAST_DASH.put(p.getUUID(), now);
        float yaw = p.getYRot() * ((float) Math.PI / 180F);
        Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw)).scale(MatiasBalance.DASH_SPEED);
        p.setDeltaMovement(back.x, MatiasBalance.DASH_HOP, back.z);
        p.hurtMarked = true;
        p.fallDistance = 0;
        var level = (ServerLevel) p.level();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 0.2, p.getZ(), 12, .3, .1, .3, .04);
        level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 6, .2, .4, .2, .02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1, 1.4F);
        MatiasNetwork.dash(p);
    }

    // ---------------------------------------------------------------- the book (tap J)
    private static void throwBook(ServerPlayer p) {
        if (!set(p) || AdministrativeEffects.blocksSpecial(p)) return;
        var out = FLYING.get(p.getUUID());
        if (out != null && !out.isRemoved()) return;
        var book = new MatiasBook(ModEntities.MATIAS_BOOK.get(), p.level());
        book.launch(p);
        p.level().addFreshEntity(book);
        FLYING.put(p.getUUID(), book);
        MatiasData.root(p).putBoolean("bookOut", true);
        MatiasNetwork.sync(p);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, 0.6F);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
    }
    /** The book is back in his hands (or lost). */
    public static void bookBack(ServerPlayer p, MatiasBook book) {
        if (FLYING.get(p.getUUID()) == book) FLYING.remove(p.getUUID());
        MatiasData.root(p).remove("bookOut");
        MatiasNetwork.sync(p);
    }
    /** The book touched a living entity: 8 damage, and if it owns an ability under observation, it is stolen. */
    public static void bookHit(ServerPlayer p, LivingEntity hit) {
        if (!MatiasAbilities.friend(p, hit)) {
            hit.invulnerableTime = 0;
            hit.hurt(p.damageSources().thrown(p, p), MatiasBalance.BOOK_DAMAGE);
        }
        String id = MatiasAbilities.idFor(hit);
        // Only the temporary ability he chose in the Offlinepedia is stolen.
        if (id == null || !id.equals(MatiasData.selected(p)) || !MatiasData.observing(p, id, CharacterAbilities.now(p)) || MatiasData.hasStolen(p, id)) return;
        var ability = MatiasAbilities.get(id, (ServerLevel) p.level());
        if (ability == null) return;
        MatiasData.addStolen(p, ability);
        MatiasData.observed(p).remove(id);
        p.displayClientMessage(Component.literal("¡Robaste ").withStyle(ChatFormatting.GOLD).append(ability.name().copy().withStyle(ChatFormatting.YELLOW)).append(Component.literal("!").withStyle(ChatFormatting.GOLD)), true);
        var level = (ServerLevel) p.level();
        level.sendParticles(ParticleTypes.ENCHANT, hit.getX(), hit.getY(0.6), hit.getZ(), 40, .4, .6, .4, .6);
        level.playSound(null, hit.getX(), hit.getY(), hit.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.2F, 1.2F);
        MatiasNetwork.sync(p);
    }

    // ---------------------------------------------------------------- the ultimate (hold J)
    private static void open(ServerPlayer p, long now) {
        if (!set(p) || AdministrativeEffects.blocksSpecial(p)) return;
        String id = MatiasData.selected(p);
        if (id.isEmpty() || !MatiasData.hasStolen(p, id) && !MatiasData.observing(p, id, now)) { say(p, "Elige una habilidad en la Offlinepedia (N)", ChatFormatting.GRAY); return; }
        if (now < MatiasData.ultReady(p)) { say(p, "La definitiva se recarga: " + (MatiasData.ultReady(p) - now + 19) / 20 + " s", ChatFormatting.GRAY); return; }
        var ability = MatiasAbilities.get(id, (ServerLevel) p.level());
        if (ability == null) return;
        MatiasData.openUlt(p, id, now + MatiasBalance.ULT_TICKS);
        // A fresh book: every ability in it starts ready.
        MatiasData.root(p).remove("recharge");
        MatiasCopies.clear(p, MatiasCopies.INTEGRATION);
        load(p, ability, now + MatiasBalance.ULT_TICKS);
        MatiasNetwork.book(p, true);
        MatiasOpening.begin(p, now);
        MatiasNetwork.ultPose(p);
        var level = (ServerLevel) p.level();
        level.sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY(1.2), p.getZ(), 80, .6, .8, .6, 1);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY(0.5), p.getZ(), 40, .5, .8, .5, .05);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.5F, 0.8F);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.5F, 0.6F);
        p.displayClientMessage(Component.literal("Libro abierto: ").withStyle(ChatFormatting.DARK_PURPLE).append(ability.name().copy().withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(" · " + MatiasBalance.ULT_TICKS / 1200 + ":00 · J para usarla").withStyle(ChatFormatting.DARK_PURPLE)), true);
        MatiasNetwork.sync(p);
    }
    /**
     * The open book's ability and what the Pechera takes with it: a character's four pieces (piece by piece, his
     * passives and the set his own ultimate needs), or the creature's stats and traits; nothing from anyone who hits him.
     */
    private static void load(ServerPlayer p, MatiasAbilities.Ability ability, long end) {
        String id = ability.id();
        MatiasData.root(p).putString("ultId", id);
        MatiasData.root(p).put("ultMeta", ability.meta());
        MatiasData.selected(p, id);
        MatiasCopies.clear(p, MatiasCopies.ULTIMATE);
        var kit = id.startsWith("player:") ? id.equals("player:" + M) ? null : MatiasCopies.characterKit(id.substring(7), end)
                : MatiasCopies.creatureKit(id, p, end);
        if (kit != null) MatiasCopies.give(p, MatiasCopies.ULTIMATE, kit, null);
    }
    /** Another ability while the book is open (the 3 minutes go on). Not while a borrowed character ultimate runs. */
    private static void turnTo(ServerPlayer p, String id, long now) {
        if (net.smartgo.smartcraft.ability.ExioUltimate.active(p) || net.smartgo.smartcraft.ability.PulgaAbility.active(p)
                || net.smartgo.smartcraft.ability.LactoblastAbility.active(p) || net.smartgo.smartcraft.ability.AbilityCasting.isCasting(p)) {
            say(p, "Espera a que termine la definitiva que estás usando", ChatFormatting.GRAY);
            return;
        }
        var ability = MatiasAbilities.get(id, (ServerLevel) p.level());
        if (ability == null) return;
        load(p, ability, MatiasData.ultEnd(p));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2F, 1.1F);
        long left = MatiasData.recharge(p).getLong(id) - now;
        p.displayClientMessage(Component.literal("Página: ").withStyle(ChatFormatting.DARK_PURPLE).append(ability.name().copy().withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(left > 0 ? " · recarga " + (left + 19) / 20 + " s" : " · disponible").withStyle(ChatFormatting.DARK_PURPLE)), true);
        MatiasNetwork.sync(p);
    }
    public static void close(ServerPlayer p, long now, boolean early) {
        if (!MatiasData.bookOpen(p)) return;
        MatiasOpening.end(p);
        MatiasData.closeUlt(p, now + MatiasBalance.ULT_COOLDOWN);
        MatiasData.root(p).remove("ultMeta");
        MatiasCopies.clear(p, MatiasCopies.ULTIMATE);
        MatiasNetwork.book(p, false);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 1.2F, 0.8F);
        say(p, early ? "Cerraste el libro" : "El libro se cerró", ChatFormatting.GRAY);
        MatiasNetwork.sync(p);
    }
    /** /smartability reset: the ultimate can open again, and every ability in the open book is ready. */
    public static void resetRecharges(ServerPlayer p) {
        if (!MatiasData.has(p)) return;
        MatiasData.root(p).remove("ultReady");
        MatiasData.root(p).remove("recharge");
        MatiasNetwork.sync(p);
    }
    /** His body goes with the ability: the real attack's own gesture, or the one of its kind. */
    private static void gesture(ServerPlayer p, MatiasAbilities.Ability ability) {
        var own = MatiasForeign.gesture(p);
        var g = own != null ? own : MatiasGesture.of(ability.type());
        if (g != MatiasGesture.NONE) MatiasNetwork.gesture(p, g);
    }
    private static void use(ServerPlayer p, long now) {
        if (!set(p) || !MatiasData.bookOpen(p) || AdministrativeEffects.blocksSpecial(p)) return;
        String id = MatiasData.ultId(p);
        // A character's ultimate is his own, called as it is (with his own cooldown); CheemsFroger's opens on the client.
        switch (id) {
            case "player:exio" -> { CharacterAbilities.activate(p, CharacterAbilities.EXIO, new CharacterAbilities.Selection(0, false)); return; }
            case "player:franco" -> { CharacterAbilities.activate(p, CharacterAbilities.FRANCO, new CharacterAbilities.Selection(0, false)); return; }
            case "player:kannodi" -> { net.smartgo.smartcraft.ability.LactoblastAbility.begin(p); return; }
            case "player:cheemsfroger" -> { return; }
            default -> {}
        }
        var ability = MatiasAbilities.get(id, (ServerLevel) p.level());
        if (ability == null) return;
        var recharge = MatiasData.recharge(p);
        if (recharge.getLong(id) > now) { say(p, ability.name().getString() + ": " + (recharge.getLong(id) - now + 19) / 20 + " s", ChatFormatting.GRAY); return; }
        if (ability.cast().run(p)) { gesture(p, ability); recharge.putLong(id, now + ability.recharge()); MatiasNetwork.sync(p); }
    }

    // ---------------------------------------------------------------- the open book takes his hands
    static boolean handsBusy(Player p) { return MatiasData.has(p) && MatiasData.bookOpen(p); }
    @SubscribeEvent
    public static void noItemUse(PlayerInteractEvent.RightClickItem event) { if (handsBusy(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent
    public static void noBlockUse(PlayerInteractEvent.RightClickBlock event) { if (handsBusy(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent
    public static void noEntityUse(PlayerInteractEvent.EntityInteract event) { if (handsBusy(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent
    public static void noMining(PlayerInteractEvent.LeftClickBlock event) { if (handsBusy(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent
    public static void noBreaking(BlockEvent.BreakEvent event) { if (handsBusy(event.getPlayer())) event.setCanceled(true); }
    /** He can still punch with an empty hand (not during the opening film); a held weapon or tool cannot be used. */
    @SubscribeEvent
    public static void noWeapon(AttackEntityEvent event) {
        if (MatiasOpening.active(event.getEntity()) || handsBusy(event.getEntity()) && !event.getEntity().getMainHandItem().isEmpty()) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- upkeep
    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 10 != 0 || !MatiasData.has(p)) return;
        long now = CharacterAbilities.now(p);
        boolean changed = MatiasData.pruneObserved(p, now);
        if (MatiasData.bookOpen(p) && (now >= MatiasData.ultEnd(p) || !set(p))) { close(p, now, false); return; }
        if (changed) MatiasNetwork.sync(p);
    }
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && MatiasData.has(p) && MatiasData.bookOpen(p)) close(p, CharacterAbilities.now(p), false);
    }
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        MatiasCopies.apply(p);
        // Stolen abilities keep their texts in the player: refresh them from the current list (renamed ones).
        if (MatiasData.has(p)) {
            // Nothing is in the air at login: a crash mid-throw left it saved.
            MatiasData.root(p).remove("bookOut");
            var stolen = MatiasData.stolen(p);
            for (int i = 0; i < stolen.size(); i++) {
                var known = MatiasAbilities.get(stolen.getCompound(i).getString("id"), (ServerLevel) p.level());
                if (known != null) stolen.set(i, known.meta());
            }
        }
        MatiasNetwork.sync(p);
        // The ultimate outlives a relog: put the open book back in his hands (others get it from StartTracking).
        if (MatiasData.has(p) && MatiasData.bookOpen(p)) MatiasNetwork.book(p, true);
    }
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) MatiasNetwork.sync(p);
    }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var p = event.getEntity();
        LAST_DASH.remove(p.getUUID()); FLYING.remove(p.getUUID());
        if (MatiasData.has(p)) MatiasData.root(p).remove("bookOut");
    }
    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { LAST_DASH.clear(); FLYING.clear(); }
    @SubscribeEvent
    public static void seen(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer watcher && event.getTarget() instanceof ServerPlayer p && MatiasData.has(p))
            MatiasNetwork.bookTo(watcher, p);
    }
}
