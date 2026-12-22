package net.smartgo.smartcraft.ability.matias;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;

/**
 * While the ultimate's opening film runs ({@link MatiasBalance#ULT_FILM_TICKS}) Matiasmanco stays where he opened the
 * book, even in the air, and nothing hurts or pushes him (only /kill and the void still do). He cannot act either:
 * {@link MatiasActions} ignores his keys. It ends with the film, or before if the book closes. His own client stops
 * the movement keys too ({@code MatiasUltCinematic}); this is what enforces it.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasOpening {
    private MatiasOpening() {}
    /** Moved further than this in one tick: something teleported him (a command, a boss arena), so he stays there instead. */
    private static final double TELEPORTED = 8;
    private static final class Hold {
        final ServerPlayer player;
        final long end;
        Vec3 anchor;
        Hold(ServerPlayer player, long end) { this.player = player; this.end = end; anchor = player.position(); }
    }
    private static final Map<UUID, Hold> HELD = new HashMap<>();

    static void begin(ServerPlayer p, long now) {
        if (p.isPassenger()) p.stopRiding();
        p.stopUsingItem();
        HELD.put(p.getUUID(), new Hold(p, now + MatiasBalance.ULT_FILM_TICKS));
        still(p);
    }
    /** The film is over for this player (also for the game tests, which do not wait for it). */
    public static void end(ServerPlayer p) { HELD.remove(p.getUUID()); }
    public static boolean active(Entity entity) {
        if (HELD.isEmpty() || entity == null || entity.level().isClientSide) return false;
        Hold hold = HELD.get(entity.getUUID());
        return hold != null && hold.player == entity && CharacterAbilities.now(hold.player) < hold.end;
    }

    // ---------------------------------------------------------------- he does not move
    private static void still(ServerPlayer p) {
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.setSprinting(false);
        p.setShiftKeyDown(false);
        if (p.isFallFlying()) p.stopFallFlying();
    }
    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || HELD.isEmpty()) return;
        for (Hold hold : new ArrayList<>(HELD.values())) {
            var p = hold.player;
            if (p.isRemoved() || !p.isAlive() || p.isSpectator() || !active(p)) { HELD.remove(p.getUUID(), hold); continue; }
            still(p);
            double moved = p.position().distanceToSqr(hold.anchor);
            if (moved > TELEPORTED * TELEPORTED) hold.anchor = p.position();
            // His own rotation, sent as relative (so 0): only the position is corrected. Passing 0 here would turn him south.
            else if (moved > 1.0E-6) p.connection.teleport(hold.anchor.x, hold.anchor.y, hold.anchor.z, p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        }
    }
    @SubscribeEvent
    public static void mount(EntityMountEvent event) {
        if (event.isMounting() && (active(event.getEntityMounting()) || active(event.getEntityBeingMounted()))) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void pearl(EntityTeleportEvent.EnderPearl event) { if (active(event.getPlayer())) event.setCanceled(true); }
    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { if (event.getEntity() instanceof ServerPlayer p) end(p); }
    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { if (event.getEntity() instanceof ServerPlayer p) end(p); }

    // ---------------------------------------------------------------- nothing hurts or pushes him
    private static boolean immune(LivingEntity entity, DamageSource source) { return active(entity) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(LivingAttackEvent event) { if (immune(event.getEntity(), event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hurt(LivingHurtEvent event) { if (immune(event.getEntity(), event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void damage(LivingDamageEvent event) { if (immune(event.getEntity(), event.getSource())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void knockback(LivingKnockBackEvent event) { if (active(event.getEntity())) event.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void explosion(ExplosionEvent.Detonate event) { if (!HELD.isEmpty()) event.getAffectedEntities().removeIf(MatiasOpening::active); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void effect(MobEffectEvent.Applicable event) {
        if (active(event.getEntity()) && event.getEffectInstance().getEffect().getCategory() == MobEffectCategory.HARMFUL) event.setResult(Event.Result.DENY);
    }
}
