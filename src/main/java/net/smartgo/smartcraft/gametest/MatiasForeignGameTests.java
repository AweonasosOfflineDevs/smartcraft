package net.smartgo.smartcraft.gametest;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.ability.matias.*;

/**
 * Matiasmanco's stolen boss attacks. With the bosses' mods installed (a test run with them) every real attack is thrown
 * on its own platform: it must appear, hurt, stay under the cap, break nothing and spare him and his wolf. Without
 * them, the imitations must still work.
 */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MatiasForeignGameTests {
    private static final String TEMPLATE = "test/ritual_empty";
    private static final int Y = 120, APART = 80;
    /** Real attacks that do not hurt by themselves, or not a target standing still in front of a player no client moves. */
    private static final Set<String> HARMLESS = Set.of("Levantar muertos", "Invocar vex", "Oso polar", "Círculo de curación", "Ráfaga de viento", "Columnas de piedra", "Fuego fatuo", "Orbe de ácido");
    /** Iron's own code for it asks for a client class: on a dedicated server it is skipped. */
    private static final Set<String> SINGLEPLAYER = Set.of("Embestida ardiente");

    private static final class Stage {
        String boss, name; ServerPlayer p; Mob near, far; Wolf wolf; BlockPos at; Map<BlockPos, BlockState> before = new HashMap<>();
        boolean thrown; int seen; float most, total; Set<Integer> known = new HashSet<>(); Set<String> kinds = new TreeSet<>();
    }
    private static Mob dummy(ServerLevel level, double x, double y, double z) {
        var mob = EntityType.HUSK.create(level);
        mob.goalSelector.removeAllGoals(g -> true); mob.targetSelector.removeAllGoals(g -> true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000); mob.setHealth(1000);
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        mob.setPersistenceRequired(); mob.moveTo(x, y, z, 90, 0); mob.setSilent(true);
        level.addFreshEntity(mob);
        return mob;
    }
    private static ServerPlayer player(ServerLevel level, double x, double y, double z) {
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Mf" + UUID.randomUUID().toString().substring(0, 8)));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.moveTo(x, y, z, -90, 6); p.setYHeadRot(-90);
        level.addNewPlayer(p);
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 2000, batch = "matias_foreign_real")
    public static void everyRealAttackWorksAndKeepsTheRules(GameTestHelper helper) {
        var level = helper.getLevel();
        var stages = new ArrayList<Stage>();
        for (String boss : new TreeSet<>(MatiasForeign.bosses())) for (String name : MatiasForeign.names(boss)) {
            var s = new Stage(); s.boss = boss; s.name = name;
            stages.add(s);
        }
        if (stages.isEmpty()) { helper.succeed(); return; }   // none of those mods here
        var players = level.getServer().getPlayerList();
        int view = players.getViewDistance(), simulated = players.getSimulationDistance();
        players.setViewDistance(3); players.setSimulationDistance(3);
        var base = helper.absolutePos(BlockPos.ZERO);
        for (int i = 0; i < stages.size(); i++) {
            var s = stages.get(i);
            s.at = new BlockPos(base.getX() + 400 + i % 8 * APART, Y, base.getZ() + 400 + i / 8 * APART);
            for (var pos : BlockPos.betweenClosed(s.at.offset(-10, -2, -9), s.at.offset(22, -1, 9))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            for (var pos : BlockPos.betweenClosed(s.at.offset(-10, -2, -9), s.at.offset(22, 6, 9))) s.before.put(pos.immutable(), level.getBlockState(pos));
            double x = s.at.getX() + .5, z = s.at.getZ() + .5;
            s.p = player(level, x, Y, z);
        }
        // The mobs come once every arena runs: before that a slow computer may unload them and load other copies.
        helper.startSequence().thenWaitUntil(() -> {
            for (var s : stages) for (var at : new BlockPos[]{s.at, s.at.offset(3, 0, 0), s.at.offset(7, 0, 0), s.at.offset(5, 0, 2)}) helper.assertTrue(level.isPositionEntityTicking(at) && level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at)), "The arenas are not running yet");
        }).thenExecute(() -> castAll(helper, level, stages, view, simulated));
    }
    private static void castAll(GameTestHelper helper, ServerLevel level, java.util.List<Stage> stages, int view, int simulated) {
        var players = level.getServer().getPlayerList();
        for (var s : stages) {
            double x = s.at.getX() + .5, z = s.at.getZ() + .5;
            s.near = dummy(level, x + 3.5, Y, z); s.far = dummy(level, x + 6.5, Y, z);
            s.wolf = EntityType.WOLF.create(level);
            s.wolf.tame(s.p); s.wolf.setNoAi(true); s.wolf.moveTo(x + 5, Y, z + 1.6); s.wolf.setHealth(s.wolf.getMaxHealth());
            level.addFreshEntity(s.wolf);
        }
        java.util.function.Consumer<LivingHurtEvent> measure = e -> {
            for (var s : stages) if (e.getEntity() == s.near || e.getEntity() == s.far) { s.most = Math.max(s.most, e.getAmount()); s.total += e.getAmount(); }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingHurtEvent.class, measure);
        helper.runAfterDelay(80, () -> {
            for (var s : stages) {
                s.p.moveTo(s.at.getX() + .5, Y, s.at.getZ() + .5, -90, 6); s.p.setYHeadRot(-90); s.p.setOnGround(true);
                for (var e : around(level, s)) s.known.add(e.getId());
                s.thrown = MatiasAbilities.boosted(1.5F, () -> MatiasForeign.cast(s.p, s.boss, s.name));
            }
        });
        for (int t = 80; t < 330; t++) helper.runAfterDelay(t, () -> {
            for (var s : stages) {
                s.p.doTick();
                for (var e : around(level, s)) if (s.known.add(e.getId())) { s.seen++; s.kinds.add(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()))); }
            }
        });
        helper.runAfterDelay(332, () -> {
            MinecraftForge.EVENT_BUS.unregister(measure);
            var wrong = new ArrayList<String>();
            for (var s : stages) {
                String who = s.boss + " «" + s.name + "»";
                int changed = 0;
                for (var b : s.before.entrySet()) if (!level.getBlockState(b.getKey()).equals(b.getValue())) changed++;
                System.out.printf(Locale.ROOT, "[REAL] %-46s %-28s lanzado=%s daño=%.0f golpe=%.1f bloques=%d vida=%.0f lobo=%.0f %s%n", s.boss, s.name, s.thrown, s.total, s.most, changed, s.p.getHealth(), s.wolf.getHealth(), s.kinds);
                if (!s.thrown && SINGLEPLAYER.contains(s.name)) continue;
                if (!s.thrown) wrong.add(who + " no sale");
                else if (s.total <= 0 && !HARMLESS.contains(s.name)) wrong.add(who + " no hace daño");
                if (s.most > MatiasBalance.BOOST_HIT_CAP + .01) wrong.add(who + " pasa el tope: " + s.most);
                if (changed > 0) wrong.add(who + " cambia " + changed + " bloques");
                if (s.p.getHealth() < s.p.getMaxHealth()) wrong.add(who + " se daña a sí mismo");
                if (!s.wolf.isAlive() || s.wolf.getHealth() < s.wolf.getMaxHealth()) wrong.add(who + " daña a su lobo");
            }
            for (var s : stages) {
                for (var e : around(level, s)) e.discard();
                level.removePlayerImmediately(s.p, Entity.RemovalReason.DISCARDED);
                for (var pos : s.before.keySet()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            players.setViewDistance(view); players.setSimulationDistance(simulated);
            if (wrong.isEmpty()) helper.succeed(); else helper.fail(wrong.size() + ": " + String.join("; ", wrong));
        });
    }
    private static List<Entity> around(ServerLevel level, Stage s) {
        return level.getEntities((Entity) null, new AABB(s.at).inflate(34, 24, 34), e -> !(e instanceof ServerPlayer));
    }

    /** Whatever is installed, each boss with real attacks gives an ability that runs. */
    @GameTest(template = TEMPLATE, timeoutTicks = 200, batch = "matias_foreign_imitation")
    public static void everyBossAbilityStillRuns(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(2, 2, 4));
        var p = player(level, at.getX() + .5, at.getY(), at.getZ() + .5);
        p.setXRot(-75);   // nothing it shoots reaches the other test's stages
        var foe = dummy(level, at.getX() + 5.5, at.getY(), at.getZ() + .5);
        helper.runAfterDelay(5, () -> {
            var wrong = new ArrayList<String>();
            for (String boss : MatiasForeign.bosses()) {
                if (!MatiasForeign.names(boss).isEmpty()) continue;   // the other test's
                var ability = MatiasAbilities.get(boss, level);
                if (ability == null || ability.name().getString().isBlank() || !ability.cast().run(p)) wrong.add(boss);
            }
            foe.discard();
            level.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
            helper.assertTrue(wrong.isEmpty(), "sin habilidad: " + wrong);
        });
        // What they shot is gone before anyone else's test.
        helper.runAfterDelay(60, () -> {
            for (var e : level.getEntities((Entity) null, new AABB(at).inflate(400), e -> e instanceof net.minecraft.world.entity.projectile.Projectile)) e.discard();
            helper.succeed();
        });
    }
}
