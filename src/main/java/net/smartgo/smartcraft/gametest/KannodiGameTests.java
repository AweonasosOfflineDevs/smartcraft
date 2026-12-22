package net.smartgo.smartcraft.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.*;
import net.smartgo.smartcraft.item.ModItems;

/** Kannodi set + Lactoblast MK-IV. Namespace "smartcraft" so runGameTestServer actually executes them. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KannodiGameTests {
    /** One batch per test: beams (40 blocks) and explosions must not reach a neighbouring test running in parallel. */
    private static final String TEMPLATE = "test/ritual_empty", BATCH = "kannodi";
    /** ServerPlayer.spawnInvulnerableTime starts at 60 and only counts down while the player is ticked. */
    private static final int SPAWN_PROTECTION = 65;
    private static final int ENTITY_SETTLE = 5;
    /** Guards against trivially passing: the targets must be found by the same query the damage uses. */
    private static void visible(GameTestHelper helper, Entity... entities) {
        for (Entity e : entities) helper.assertTrue(helper.getLevel().getEntities(null, e.getBoundingBox()).contains(e), "Test entity not loaded: " + e);
    }

    private static void floor(GameTestHelper helper) {
        // Own the whole corridor: other suites may leave blocks in the shared test world.
        for (int x = 0; x < 9; x++) for (int z = 0; z < 15; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 7; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    private static ServerPlayer player(GameTestHelper helper, int x, int z, float yaw) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Kannodi" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, yaw, 0);
        player.setYHeadRot(yaw); // LivingEntity starts with a random head yaw
        return player;
    }
    private static ServerPlayer caster(GameTestHelper helper) { ServerPlayer p = player(helper, 2, 2, 0); equip(p); return p; }
    private static void equip(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.KANNODI_HEAD.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.KANNODI_SUIT.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.KANNODI_TROUSERS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.KANNODI_SHOES.get()));
    }
    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        zombie.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 180, 0);
        // Persistent: a player left elsewhere in the test world (more than 128 blocks off) would despawn it at once.
        zombie.setNoAi(true); zombie.setPersistenceRequired(); helper.getLevel().addFreshEntity(zombie); return zombie;
    }
    /** Lactoblast: the ultimate has evolved (full Clavos de la Venganza reserve), so R fires it. */
    private static boolean activate(ServerPlayer player) {
        KannodiPassives.addCharge(player, KannodiBalance.NAILS_MAX_CHARGE);
        return CharacterAbilities.activate(player, CharacterAbilities.KANNODI, new CharacterAbilities.Selection(-1, false));
    }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1.0E-3; }
    private static void cleanup(ServerPlayer... players) {
        for (ServerPlayer p : players) { LactoblastAbility.forceCancel(p); CharacterAbilities.startCooldown(p, CharacterAbilities.KANNODI, 0); }
    }

    // 1, 2, 3 -----------------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_1", timeoutTicks = 40)
    public static void activationNeedsFullSetAndRespectsCooldown(GameTestHelper helper) {
        var player = player(helper, 2, 2, 0);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.KANNODI_HEAD.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.KANNODI_SUIT.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.KANNODI_TROUSERS.get()));
        helper.assertFalse(CharacterAbilities.fullSet(player, CharacterAbilities.KANNODI), "Three pieces are not a full set");
        helper.assertFalse(activate(player), "Three pieces must not activate Lactoblast");
        helper.assertTrue(LactoblastAbility.phase(player) == LactoblastAbility.Phase.IDLE
                && CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) == 0, "A rejected activation must not start the cooldown");
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHEEMSFROGER_BOOTS.get()));
        helper.assertFalse(activate(player), "Another character's piece must not complete the set");
        equip(player);
        helper.assertTrue(activate(player), "Four Kannodi pieces must activate Lactoblast");
        helper.assertTrue(LactoblastAbility.phase(player) == LactoblastAbility.Phase.CHARGING, "Activation must enter CHARGING");
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) == LactoblastBalance.COOLDOWN_TICKS,
                "Cooldown must start on a successful activation");
        helper.assertFalse(activate(player), "A second instance must never start while one is running");
        LactoblastAbility.forceCancel(player);
        helper.assertTrue(LactoblastAbility.phase(player) == LactoblastAbility.Phase.COOLDOWN, "Cancelled cast must leave the ability in COOLDOWN");
        helper.assertFalse(activate(player), "Activation during cooldown must be rejected by the server");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); equip(player);
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) == LactoblastBalance.COOLDOWN_TICKS,
                "Unequipping must not reset the cooldown");
        cleanup(player); helper.succeed();
    }

    // 4, 5, 6 + "never stuck" ------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_2", timeoutTicks = SPAWN_PROTECTION + LactoblastBalance.TOTAL_TICKS + 60)
    public static void invulnerableAndImmovableUntilTheEnd(GameTestHelper helper) {
        floor(helper);
        var player = caster(helper); helper.getLevel().addNewPlayer(player);
        var attacker = zombie(helper, 6, 2);
        // Wait out vanilla spawn protection first, otherwise it would hide a broken invulnerability.
        helper.runAfterDelay(SPAWN_PROTECTION, () -> protectedPhase(helper, player, attacker));
    }
    private static void protectedPhase(GameTestHelper helper, ServerPlayer player, Zombie attacker) {
        helper.assertTrue(player.hurt(player.damageSources().generic(), 1), "Baseline: the player is damageable before the ability");
        player.setHealth(player.getMaxHealth());
        float health = player.getHealth();
        Vec3 anchor = player.position();
        helper.assertTrue(activate(player), "Activation");
        Runnable assertProtected = () -> {
            helper.assertFalse(player.hurt(player.damageSources().generic(), 6), "Physical damage must be ignored");
            helper.assertFalse(player.hurt(player.damageSources().mobAttack(attacker), 6), "Entity damage must be ignored");
            helper.assertFalse(player.hurt(player.damageSources().magic(), 6), "Magic damage must be ignored");
            helper.assertFalse(player.hurt(player.damageSources().arrow(null, attacker), 6), "Projectile damage must be ignored");
            helper.assertFalse(player.hurt(player.damageSources().explosion(null, null), 6), "Explosion damage must be ignored");
            helper.assertFalse(player.hurt(player.damageSources().inFire(), 6), "Environmental damage must be ignored");
            // /kill and the void are the exception: they always work (1 point here, given back at once).
            for (var source : new net.minecraft.world.damagesource.DamageSource[]{player.damageSources().genericKill(), player.damageSources().fellOutOfWorld()}) {
                player.invulnerableTime = 0;
                helper.assertTrue(player.hurt(source, 1) && player.getHealth() < health, "/kill and the void must get through: " + source.getMsgId());
                player.setHealth(health); player.invulnerableTime = 0;
            }
            player.knockback(3, 0, -1);
            helper.assertTrue(player.getDeltaMovement().lengthSqr() < 1.0E-6, "Knockback must be cancelled");
            helper.getLevel().explode(null, player.getX(), player.getY() + .5, player.getZ() + 1.5, 3, Level.ExplosionInteraction.NONE);
            helper.assertTrue(player.getDeltaMovement().lengthSqr() < 1.0E-6, "Explosions must not push the caster");
            helper.assertFalse(player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 4)) && player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Harmful control effects must be rejected");
            helper.assertTrue(player.getHealth() == health, "Health must be untouched");
            float yaw = player.getYRot(), pitch = player.getXRot();
            player.setYRot(137); player.setXRot(12);
            player.setPos(anchor.x + 3, anchor.y + 1, anchor.z - 2);
            LactoblastAbility.tick();
            helper.assertTrue(player.position().distanceToSqr(anchor) < 1.0E-6, "Any displacement must be undone (anchor)");
            helper.assertTrue(player.getYRot() == 137 && player.getXRot() == 12, "Putting him back must not turn his aim: " + player.getYRot() + " / " + player.getXRot());
            player.setYRot(yaw); player.setXRot(pitch);
        };
        assertProtected.run();
        helper.runAfterDelay(LactoblastBalance.CHARGE_TICKS + 5, () -> {
            helper.assertTrue(LactoblastAbility.phase(player) == LactoblastAbility.Phase.FIRING, "Must be FIRING after the preparation");
            assertProtected.run();
        });
        helper.runAfterDelay(LactoblastBalance.TOTAL_TICKS + 5, () -> {
            helper.assertFalse(LactoblastAbility.active(player), "Protection must end with the ability");
            helper.assertTrue(LactoblastAbility.phase(player) == LactoblastAbility.Phase.COOLDOWN, "Must be in COOLDOWN after firing");
            player.invulnerableTime = 0;
            helper.assertTrue(player.hurt(player.damageSources().generic(), 2) && player.getHealth() < health, "Normal damage must apply again");
            player.knockback(1, 0, -1);
            helper.assertTrue(player.getDeltaMovement().lengthSqr() > 1.0E-4, "Knockback must apply again");
            cleanup(player); attacker.discard(); player.discard(); helper.succeed();
        });
    }

    // 7, 8, 9 -----------------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_3", timeoutTicks = 40)
    public static void beamsFollowTheCameraDirection(GameTestHelper helper) {
        floor(helper);
        var player = caster(helper);
        helper.assertTrue(activate(player), "Activation");
        for (float[] look : new float[][]{{0, 0}, {90, 0}, {-135, 0}, {30, -60}, {30, 60}}) {
            player.setYRot(look[0]); player.setXRot(look[1]);
            player.setYHeadRot(look[0] + 70); // head out of sync on purpose: the aim must be the camera (yRot/xRot)
            Vec3 view = Vec3.directionFromRotation(look[1], look[0]);
            var beams = LactoblastGeometry.serverBeams(player);
            helper.assertTrue(beams.length == 4, "Four lasers");
            for (int i = 0; i < 4; i++) {
                var beam = beams[i];
                helper.assertTrue(beam.length() > .5, "Beam " + i + " must have length at yaw " + look[0] + " pitch " + look[1]);
                Vec3 dir = beam.end().subtract(beam.start()).normalize();
                helper.assertTrue(dir.dot(view) > .9999, "Beam " + i + " must follow the camera (yaw " + look[0] + ", pitch " + look[1] + ")");
                for (int j = 0; j < i; j++)
                    helper.assertTrue(beams[j].start().distanceToSqr(beam.start()) > 1.0E-4, "Each laser must have its own origin");
            }
            if (look[1] > 0) helper.assertTrue(beams[0].blocked() && beams[0].length() < 5, "Aiming down must stop at the floor");
            // GameTest encases the structure in barriers, so "up" only has to clear the caster comfortably.
            if (look[1] < 0) helper.assertTrue(beams[0].length() > 2, "Aiming up must not be blocked next to the caster");
        }
        cleanup(player); helper.succeed();
    }

    // 10, 11, 12, 15 ----------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_4", timeoutTicks = 40)
    public static void lasersCombineAndPierceEntities(GameTestHelper helper) {
        floor(helper);
        var player = caster(helper);
        // Single laser: a thin box crossed by exactly one beam (geometry used by the real damage path).
        var beams = LactoblastGeometry.serverBeams(player);
        Vec3 p0 = beams[0].start().add(beams[0].end().subtract(beams[0].start()).normalize().scale(6));
        // Raised 0.08 above beam 0 (top-left): beam 2 sits 0.1 below it, so only beam 0 crosses this box.
        AABB thin = new AABB(p0, p0).move(0, .08, 0).inflate(.02);
        helper.assertTrue(LactoblastGeometry.count(LactoblastGeometry.hitMask(thin, beams)) == 1, "A target crossed by one laser counts one laser");
        helper.assertTrue(near(LactoblastAbility.rawDamage(AbilityBalance.TargetKind.MOB, 1), 4)
                && near(LactoblastAbility.rawDamage(AbilityBalance.TargetKind.MOB, 4), 16), "Mob damage = 4 per laser");
        var front = zombie(helper, 2, 6); var behind = zombie(helper, 2, 9); var aside = zombie(helper, 6, 6);
        // Let the forced test chunks become entity-accessible before querying them.
        helper.runAfterDelay(ENTITY_SETTLE, () -> {
            visible(helper, front, behind, aside);
            float expected = LactoblastAbility.finalDamage(front, 4);
            var hits = LactoblastAbility.pulse(player);
            helper.assertTrue(hits.getOrDefault(front, 0) == 4, "All four lasers must hit the front target: " + hits);
            helper.assertTrue(hits.getOrDefault(behind, 0) == 4, "Lasers must pierce through entities to the second target: " + hits + " beams=" + java.util.Arrays.toString(LactoblastGeometry.serverBeams(player)) + " box=" + behind.getBoundingBox());
            helper.assertFalse(hits.containsKey(aside), "Targets off the beams must not be hit");
            helper.assertTrue(near(front.getHealth(), front.getMaxHealth() - expected) && near(behind.getHealth(), behind.getMaxHealth() - expected),
                    "One combined impact per target (" + expected + ") must be applied; got " + front.getHealth() + " / " + behind.getHealth());
            helper.assertTrue(expected > 15 && expected < 16, "50% armor penetration vs zombie natural armor: " + expected);
            cleanup(player); front.discard(); behind.discard(); aside.discard(); helper.succeed();
        });
    }

    // 13 ----------------------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_5", timeoutTicks = 40)
    public static void wallsStopTheLasers(GameTestHelper helper) {
        floor(helper);
        for (int x = 0; x < 5; x++) for (int y = 2; y < 5; y++) helper.setBlock(new BlockPos(x, y, 5), Blocks.STONE);
        var player = caster(helper); var hidden = zombie(helper, 2, 8);
        helper.runAfterDelay(ENTITY_SETTLE, () -> {
            visible(helper, hidden);
            var hits = LactoblastAbility.pulse(player);
            helper.assertTrue(hits.isEmpty() && hidden.getHealth() == hidden.getMaxHealth(), "No damage through solid blocks");
            for (var beam : LactoblastGeometry.serverBeams(player))
                helper.assertTrue(beam.blocked() && beam.end().z < helper.absolutePos(new BlockPos(0, 0, 5)).getZ() + .01, "Beam must end at the wall");
            cleanup(player); hidden.discard(); helper.succeed();
        });
    }

    // 14, 16 + teams / PvP ----------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_6", timeoutTicks = SPAWN_PROTECTION + 40)
    public static void damageByTargetKindTeamsAndPvp(GameTestHelper helper) {
        floor(helper);
        var player = caster(helper);
        var enemy = player(helper, 2, 6, 180); helper.getLevel().addNewPlayer(enemy);
        helper.runAfterDelay(SPAWN_PROTECTION, () -> damageByKind(helper, player, enemy));
    }
    private static void damageByKind(GameTestHelper helper, ServerPlayer player, ServerPlayer enemy) {
        var server = helper.getLevel().getServer(); boolean pvp = server.isPvpAllowed();
        server.setPvpAllowed(true);
        float expectedPlayer = LactoblastAbility.finalDamage(enemy, 4);
        helper.assertTrue(near(expectedPlayer, 6), "Player: 1.5 per laser, 4 lasers, no armor = 6");
        var playerHits = LactoblastAbility.pulse(player);
        helper.assertTrue(near(enemy.getHealth(), enemy.getMaxHealth() - 6), "Enemy player must take 6: " + enemy.getHealth()
                + " hits=" + playerHits.get(enemy) + " dy=" + (enemy.getY() - player.getY()) + " box=" + enemy.getBoundingBox() + " pose=" + enemy.getPose());
        server.setPvpAllowed(false); enemy.setHealth(enemy.getMaxHealth());
        LactoblastAbility.pulse(player);
        helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth(), "PvP disabled must spare players");
        server.setPvpAllowed(true);
        var scoreboard = helper.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("kannodi_" + UUID.randomUUID().toString().substring(0, 8));
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team); scoreboard.addPlayerToTeam(enemy.getScoreboardName(), team);
        LactoblastAbility.pulse(player);
        helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth(), "Teammates must never be damaged");
        scoreboard.removePlayerTeam(team); enemy.discard();

        var boss = EntityType.WARDEN.create(helper.getLevel()); boss.setNoAi(true);
        var pos = helper.absolutePos(new BlockPos(2, 2, 7)); boss.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 180, 0);
        helper.getLevel().addFreshEntity(boss);
        helper.assertTrue(AbilityTargeting.kind(boss) == AbilityBalance.TargetKind.BOSS, "Warden is classified as boss by smartcraft:ability_bosses");
        var mob = zombie(helper, 6, 7);
        helper.assertTrue(AbilityTargeting.kind(mob) == AbilityBalance.TargetKind.MOB, "A hostile zombie is a normal mob, not a boss");
        float before = boss.getHealth();
        LactoblastAbility.pulse(player);
        helper.assertTrue(near(before - boss.getHealth(), LactoblastAbility.finalDamage(boss, 4)) && near(LactoblastAbility.rawDamage(AbilityBalance.TargetKind.BOSS, 4), 20),
                "Boss: 5 per laser; took " + (before - boss.getHealth()));
        server.setPvpAllowed(pvp); cleanup(player); boss.discard(); mob.discard(); helper.succeed();
    }

    // 17 ----------------------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_7", timeoutTicks = 40)
    public static void losingAPieceEndsTheAbility(GameTestHelper helper) {
        var player = caster(helper);
        helper.assertTrue(activate(player), "Activation");
        player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        LactoblastAbility.tick();
        helper.assertFalse(LactoblastAbility.active(player), "Losing a piece must end the ability (no freeze, no invulnerability)");
        helper.assertTrue(player.hurt(player.damageSources().genericKill(), 1), "Damage must apply again");
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) > LactoblastBalance.COOLDOWN_TICKS - 5,
                "Cooldown is kept");
        cleanup(player); helper.succeed();
    }

    // 18 ----------------------------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_8", timeoutTicks = 40)
    public static void deathEndsTheAbilityAndKeepsCooldown(GameTestHelper helper) {
        var player = caster(helper);
        helper.assertTrue(activate(player), "Activation");
        // A real, uncovered death (/kill): EUFORIA (helmet) cancels covered deaths, which are then not deaths at all.
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(player, player.damageSources().genericKill()));
        helper.assertFalse(LactoblastAbility.active(player), "Death must end the ability");
        CharacterAbilities.startCooldown(player, CharacterAbilities.KANNODI, 0); equip(player);
        helper.assertTrue(activate(player), "Second activation for the health path");
        player.setHealth(0); LactoblastAbility.tick();
        helper.assertFalse(LactoblastAbility.active(player), "A caster at 0 health is never kept channeling");
        var respawned = caster(helper);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, player, true));
        helper.assertTrue(CharacterAbilities.cooldown(respawned, CharacterAbilities.KANNODI) > LactoblastBalance.COOLDOWN_TICKS - 5,
                "Cooldown must survive death");
        helper.assertFalse(LactoblastAbility.active(respawned), "The respawned player is free");
        cleanup(player, respawned); helper.succeed();
    }

    // 19, 20 + forced cancel --------------------------------------------------------------------
    @GameTest(template = TEMPLATE, batch = BATCH + "_9", timeoutTicks = 40)
    public static void dimensionLogoutAndForcedCancel(GameTestHelper helper) throws Exception {
        var player = caster(helper);
        helper.assertTrue(activate(player), "Activation");
        var travel = new EntityTravelToDimensionEvent(player, Level.NETHER);
        MinecraftForge.EVENT_BUS.post(travel);
        helper.assertTrue(travel.isCanceled(), "Portals must not pull the channeling caster away");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
        helper.assertFalse(LactoblastAbility.active(player), "A forced dimension change ends the ability");
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) > LactoblastBalance.COOLDOWN_TICKS - 5, "Cooldown survives dimension change");

        CharacterAbilities.startCooldown(player, CharacterAbilities.KANNODI, 0);
        helper.assertTrue(activate(player), "Activation before logout");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
        helper.assertFalse(LactoblastAbility.active(player), "Logout ends the ability");
        CompoundTag saved = player.saveWithoutId(new CompoundTag());
        var rejoined = player(helper, 2, 2, 0); rejoined.load(saved); equip(rejoined);
        int left = CharacterAbilities.cooldown(rejoined, CharacterAbilities.KANNODI);
        helper.assertTrue(left > LactoblastBalance.COOLDOWN_TICKS - 5, "Reconnecting must not reset the cooldown: " + left);
        helper.assertFalse(activate(rejoined), "Reconnected player is still in cooldown");
        helper.assertFalse(LactoblastAbility.active(rejoined), "Reconnected player is not frozen/invulnerable");

        CharacterAbilities.startCooldown(rejoined, CharacterAbilities.KANNODI, 0);
        helper.assertTrue(activate(rejoined), "Activation before forced cancel");
        int cancelled = helper.getLevel().getServer().getCommands().getDispatcher().execute("smartability cancel",
                rejoined.createCommandSourceStack().withPermission(2));
        helper.assertTrue(cancelled == 1 && !LactoblastAbility.active(rejoined), "Operator cancel must release the caster");
        cleanup(player, rejoined); helper.succeed();
    }

    // 10. Lactosil: with the reserve not full, R needs a picked enemy; six milk missiles chase it; short cooldown.
    @GameTest(template = TEMPLATE, batch = BATCH + "_10", timeoutTicks = LactoblastBalance.LACTOSIL_POSE_TICKS + 100)
    public static void lactosilMissilesChaseThePickedEnemy(GameTestHelper helper) {
        ServerPlayer player = caster(helper);
        Zombie zombie = zombie(helper, 2, 10);
        helper.assertFalse(CharacterAbilities.activate(player, CharacterAbilities.KANNODI, new CharacterAbilities.Selection(-1, false)),
                "Lactosil needs a target");
        helper.assertTrue(CharacterAbilities.activate(player, CharacterAbilities.KANNODI, new CharacterAbilities.Selection(zombie.getId(), false)),
                "Lactosil on the zombie");
        helper.assertFalse(LactoblastAbility.active(player), "Lactosil does not freeze him like Lactoblast");
        int cooldown = CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI);
        helper.assertTrue(cooldown > LactoblastBalance.LACTOSIL_COOLDOWN_TICKS - 3 && cooldown <= LactoblastBalance.LACTOSIL_COOLDOWN_TICKS,
                "Lactosil cooldown is its own: " + cooldown);
        helper.runAtTickTime(LactoblastBalance.LACTOSIL_POINT_TICKS + 2, () -> helper.assertTrue(
                !helper.getLevel().getEntitiesOfClass(net.smartgo.smartcraft.entity.MilkMissile.class, new AABB(player.blockPosition()).inflate(20)).isEmpty(),
                "Missiles are flying"));
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] < 2) return;
            if (!zombie.isAlive() || zombie.getHealth() < zombie.getMaxHealth() - 10) {
                // Nothing may outlive the test: the rest of the launches and the missiles still flying.
                LactosilAbility.cancel(player);
                helper.getLevel().getEntitiesOfClass(net.smartgo.smartcraft.entity.MilkMissile.class, new AABB(player.blockPosition()).inflate(64)).forEach(Entity::discard);
                zombie.discard(); cleanup(player); helper.succeed();
            }
            else if (tick[0] > LactoblastBalance.LACTOSIL_POSE_TICKS + 80)
                helper.fail("The missiles never reached it: " + zombie.getHealth() + " / " + zombie.getMaxHealth());
        });
    }

    // 10b. A milk jar: a strong target that survives is slowed (more per jar); the splash hurts and slows the ones around.
    @GameTest(template = TEMPLATE, batch = BATCH + "_10b", timeoutTicks = 40)
    public static void milkJarSplashesAndSlows(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = caster(helper);
        Zombie strong = zombie(helper, 4, 8), neighbour = zombie(helper, 5, 8), far = zombie(helper, 4, 13);
        strong.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        strong.setHealth(200);
        helper.runAfterDelay(ENTITY_SETTLE, () -> {
            visible(helper, strong, neighbour, far);
            LactosilAbility.hit(player, strong);
            LactosilAbility.splash(helper.getLevel(), strong.getBoundingBox().getCenter(), player, strong);
            helper.assertTrue(strong.isAlive() && strong.getHealth() < 200, "The jar hurt the strong one: " + strong.getHealth());
            MobEffectInstance slow = strong.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            helper.assertTrue(slow != null && slow.getAmplifier() == 0, "It survived, so it is slowed");
            float afterOne = strong.getHealth();
            helper.assertTrue(neighbour.getHealth() < neighbour.getMaxHealth(), "The splash hurt the one beside it");
            helper.assertTrue(neighbour.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The splash slowed the one beside it");
            helper.assertTrue(far.getHealth() == far.getMaxHealth() && !far.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Out of the splash");
            LactosilAbility.hit(player, strong);
            LactosilAbility.splash(helper.getLevel(), strong.getBoundingBox().getCenter(), player, strong);
            helper.assertTrue(strong.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 1, "A second jar slows it more");
            helper.assertTrue(afterOne - strong.getHealth() <= LactoblastBalance.missileDamage(AbilityBalance.TargetKind.MOB) + 1.0E-3,
                    "The splash does not hit the one the jar hit straight on");
            strong.discard(); neighbour.discard(); far.discard(); cleanup(player); helper.succeed();
        });
    }

    // 11. Evolved: with the reserve full, R fires Lactoblast (its 60 s cooldown) and spends the reserve.
    @GameTest(template = TEMPLATE, batch = BATCH + "_11", timeoutTicks = 40)
    public static void fullReserveEvolvesIntoLactoblast(GameTestHelper helper) {
        ServerPlayer player = caster(helper);
        KannodiPassives.addCharge(player, KannodiBalance.NAILS_MAX_CHARGE);
        helper.assertTrue(LactosilAbility.evolved(player), "A full reserve evolves the ultimate");
        helper.assertTrue(CharacterAbilities.activate(player, CharacterAbilities.KANNODI, new CharacterAbilities.Selection(-1, false)), "Lactoblast");
        helper.assertTrue(LactoblastAbility.active(player), "It is Lactoblast");
        helper.assertTrue(KannodiPassives.charge(player) == 0, "It spent the reserve");
        helper.assertTrue(CharacterAbilities.cooldown(player, CharacterAbilities.KANNODI) > LactoblastBalance.COOLDOWN_TICKS - 3, "Lactoblast cooldown");
        cleanup(player); helper.succeed();
    }
}
