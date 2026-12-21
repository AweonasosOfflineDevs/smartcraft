package net.smartgo.smartcraft.ability.matias;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.CharacterAbilities;

/**
 * The piece passives. Casco: abilities he witnesses (attacks, shots, teleports, explosions of someone in sight, or
 * done to him) stay observed for a minute and hurt him half. Pechera: whoever reaches him with an attack is integrated
 * for a minute. Pantalones: creatures in sight go into the catalog. All driven by events except the catalog, which
 * looks once a second and only around players wearing the pants.
 */
@Mod.EventBusSubscriber(modid = SmartCraft.MOD_ID)
public final class MatiasPassives {
    private MatiasPassives() {}
    private static final String M = MatiasBalance.CHARACTER;

    // ================================================================== casco: observation
    /** Someone used an ability: every helmet wearer who sees it (or receives it) observes it. */
    static void witnessed(@Nullable LivingEntity user, @Nullable Entity receiver) {
        if (user == null || !(user.level() instanceof ServerLevel level)) return;
        String id = MatiasAbilities.idFor(user);
        // Another Matiasmanco is nothing to learn from (his book and stolen abilities are not his own).
        if (id == null || id.equals("player:" + M)) return;
        for (ServerPlayer p : level.players()) {
            if (p == user || !CharacterAbilities.wears(p, EquipmentSlot.HEAD, M) || p.isSpectator()) continue;
            if (p != receiver && (p.distanceToSqr(user) > MatiasBalance.OBSERVE_RADIUS * MatiasBalance.OBSERVE_RADIUS || !p.hasLineOfSight(user))) continue;
            observe(p, user, id);
        }
    }
    private static void observe(ServerPlayer p, LivingEntity user, String id) {
        long now = CharacterAbilities.now(p);
        var ability = MatiasAbilities.get(id, (ServerLevel) p.level());
        if (ability == null) return;
        // One he already stole is not learnt again (it still hurts him half, below).
        boolean fresh = !MatiasData.observing(p, id, now) && !MatiasData.hasStolen(p, id);
        long end = now + MatiasBalance.OBSERVE_TICKS;
        // Seeing it again renews the minute; the sync only goes when it matters (new, or a few seconds gained).
        if (!fresh && MatiasData.observed(p).getCompound(id).getLong("end") > end - 60) return;
        MatiasData.observe(p, ability, end);
        if (fresh) p.displayClientMessage(Component.literal("✦ Aprendiste ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("«").append(ability.name()).append("»").withStyle(ChatFormatting.AQUA))
                .append(Component.literal(" de ").withStyle(ChatFormatting.DARK_AQUA))
                .append(user.getDisplayName().copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" · temporal 1:00").withStyle(ChatFormatting.GRAY)), true);
        MatiasNetwork.sync(p);
    }
    @Nullable private static LivingEntity user(DamageSource source) {
        return source.getEntity() instanceof LivingEntity living ? living : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public static void attack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        witnessed(user(event.getSource()), event.getEntity());
    }
    @SubscribeEvent
    public static void shot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk() || !(event.getEntity() instanceof Projectile projectile)) return;
        if (projectile.getOwner() instanceof LivingEntity owner) witnessed(owner, null);
    }
    @SubscribeEvent
    public static void teleport(EntityTeleportEvent.EnderEntity event) { witnessed(event.getEntityLiving(), null); }
    @SubscribeEvent
    public static void explosion(ExplosionEvent.Start event) {
        if (!event.getLevel().isClientSide) witnessed(event.getExplosion().getIndirectSourceEntity(), null);
    }

    /** Casco: half damage from an ability under observation. */
    @SubscribeEvent
    public static void observedHurts(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !CharacterAbilities.wears(p, EquipmentSlot.HEAD, M)) return;
        var user = user(event.getSource());
        String id = user == null || user == p ? null : MatiasAbilities.idFor(user);
        if (id != null && MatiasData.observing(p, id, CharacterAbilities.now(p))) event.setAmount(event.getAmount() * MatiasBalance.OBSERVED_DAMAGE);
    }

    // ================================================================== pechera: Integración
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reached(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !CharacterAbilities.worn(p, EquipmentSlot.CHEST, M)) return;
        var user = user(event.getSource());
        if (user == null || user == p || !user.isAlive() && !(user instanceof Player)) return;
        // With the book open he takes only from the book's ability.
        if (MatiasData.bookOpen(p)) return;
        long now = CharacterAbilities.now(p);
        var old = MatiasCopies.kit(p, MatiasCopies.INTEGRATION);
        // Lasts its minute; another one can take its place only 20 s after it was absorbed.
        if (old != null && old.getLong("end") > now && now - old.getLong("start") < MatiasBalance.INTEGRATION_GAP) return;
        if (old != null && old.getLong("end") > now && old.hasUUID("src") && old.getUUID("src").equals(user.getUUID())) return;
        var kit = MatiasCopies.read(user, p, false, now + MatiasBalance.INTEGRATION_TICKS);
        kit.putUUID("src", user.getUUID());
        kit.putLong("start", now);
        MatiasCopies.give(p, MatiasCopies.INTEGRATION, kit, null);
        p.displayClientMessage(Component.literal("Integras a ").withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(user.getDisplayName()).append(Component.literal(" · sus stats 1:00").withStyle(ChatFormatting.LIGHT_PURPLE)), true);
    }

    // ================================================================== pantalones: Archivo viviente
    @SubscribeEvent
    public static void catalog(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % MatiasBalance.CATALOG_EVERY != 7) return;
        if (!CharacterAbilities.wears(p, EquipmentSlot.LEGS, M) || p.isSpectator()) return;
        var catalog = MatiasData.catalog(p);
        boolean changed = false;
        for (var e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(MatiasBalance.CATALOG_RADIUS),
                e -> e != p && e.isAlive() && !(e instanceof Player) && !e.isInvisible())) {
            String id = MatiasAbilities.idFor(e);
            if (id == null || catalog.contains(id) || !p.hasLineOfSight(e)) continue;
            catalog.put(id, MatiasCatalog.describe(e));
            changed = true;
            p.displayClientMessage(Component.literal("Nueva criatura en el archivo: ").withStyle(ChatFormatting.GREEN).append(e.getType().getDescription()), true);
        }
        if (changed) MatiasNetwork.sync(p);
    }
}
