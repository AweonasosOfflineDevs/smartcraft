package net.smartgo.smartcraft.gametest;

import java.util.ArrayList;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.SmartCraft;
import net.smartgo.smartcraft.entity.Darkgo;
import net.smartgo.smartcraft.entity.DarkgoBalance;
import net.smartgo.smartcraft.entity.ModEntities;
import net.smartgo.smartcraft.entity.SmartZombie;
import net.smartgo.smartcraft.item.ModItems;
import net.smartgo.smartcraft.item.custom.CharacterArmorProfile;
import net.smartgo.smartcraft.item.custom.CharacterArmorProtection;

/** Darkgo phase 1, Legión del Offline: both outcomes, the summon cap and refill, and that only its summons go. */
@GameTestHolder(SmartCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DarkgoGameTests {
    private static final String TEMPLATE = "test/ritual_empty";
    /** Arena: a 49x49 stone floor around (C, 1, C) with room above (summons open cracks 5-23 blocks out). */
    private static final int C = 24, HALF = 24;

    private static void arena(GameTestHelper helper) {
        // Leftovers of an earlier test here (one that failed before cleaning up): bosses, summons, fake players, items.
        var from = helper.absolutePos(new BlockPos(C - HALF - 8, -4, C - HALF - 8));
        var to = helper.absolutePos(new BlockPos(C + HALF + 8, 40, C + HALF + 8));
        var box = new net.minecraft.world.phys.AABB(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        for (var e : helper.getLevel().getEntities((net.minecraft.world.entity.Entity)null, box, e -> e instanceof Darkgo)) e.discard();
        for (var e : helper.getLevel().getEntities((net.minecraft.world.entity.Entity)null, box,
                e -> e.getPersistentData().hasUUID(Darkgo.SUMMON_CAST) || e instanceof net.minecraft.world.entity.item.ItemEntity
                        || e instanceof net.minecraft.world.entity.projectile.AbstractArrow
                        || e instanceof ServerPlayer p && p.getGameProfile().getName().startsWith("Darkgo"))) e.discard();
        for (int x = C - HALF; x <= C + HALF; x++) for (int z = C - HALF; z <= C + HALF; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            for (int y = 2; y < 12; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }
    /** A creative watcher: counts as a player in the arena, but no mob targets it. */
    private static ServerPlayer watcher(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Darkgo" + UUID.randomUUID().toString().substring(0, 8)));
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        var pos = helper.absolutePos(new BlockPos(C, 2, C - 10));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        level.addNewPlayer(player);
        player.setGameMode(GameType.CREATIVE);
        return player;
    }
    private static Darkgo darkgo(GameTestHelper helper) { return helper.spawn(ModEntities.DARKGO.get(), new BlockPos(C, 2, C)); }
    private static SmartZombie bystander(GameTestHelper helper) {
        SmartZombie zombie = helper.spawn(ModEntities.SMART_ZOMBIE.get(), new BlockPos(C + 12, 2, C + 12));
        zombie.setNoAi(true); zombie.setPersistenceRequired();
        return zombie;
    }
    private static void shoot(GameTestHelper helper, Darkgo boss, ServerPlayer player, Arrow arrow, float damage) {
        boss.hurt(helper.getLevel().damageSources().arrow(arrow, player), damage);
    }

    // 1. Shield broken: only player arrows count (once each), the summons stay, he falls vulnerable at -20 %.
    @GameTest(template = TEMPLATE, batch = "darkgo_1", timeoutTicks = 400)
    public static void shieldBrokenMakesHimVulnerable(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper);
        Darkgo boss = darkgo(helper);
        SmartZombie other = bystander(helper);
        double armor = boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        var summons = new ArrayList<Mob>();
        helper.runAtTickTime(5, boss::startLegion);
        helper.runAtTickTime(5 + DarkgoBalance.LEGION_ASCEND_TICKS + 60, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.CHANNEL, "Channelling, state " + boss.state());
            helper.assertTrue(boss.getY() > helper.absolutePos(new BlockPos(C, 2, C)).getY() + DarkgoBalance.LEGION_HEIGHT - 1, "Floats about 5 blocks up");
            int alive = boss.aliveSummons();
            helper.assertTrue(alive > 0 && alive <= DarkgoBalance.LEGION_MAX_ALIVE, "Summons in the cap, got " + alive);
            summons.addAll(boss.summons());
            float health = boss.getHealth();
            // Melee and magic do nothing to the shield or to him.
            helper.assertFalse(boss.hurt(helper.getLevel().damageSources().playerAttack(player), 100), "Melee is blocked by the shield");
            helper.assertFalse(boss.hurt(helper.getLevel().damageSources().magic(), 100), "Magic is blocked by the shield");
            helper.assertTrue(boss.shield() == DarkgoBalance.SHIELD_HEALTH && boss.getHealth() == health, "Shield and health untouched");
            // The same arrow is counted once.
            Arrow first = new Arrow(helper.getLevel(), player);
            shoot(helper, boss, player, first, 10); shoot(helper, boss, player, first, 10);
            helper.assertTrue(boss.shield() == DarkgoBalance.SHIELD_HEALTH - 10, "One arrow counts once, shield " + boss.shield());
            shoot(helper, boss, player, new Arrow(helper.getLevel(), player), DarkgoBalance.SHIELD_HEALTH);
            helper.assertTrue(boss.state() == Darkgo.State.VULNERABLE, "Broken shield: vulnerable, state " + boss.state());
            helper.assertTrue(summons.stream().noneMatch(Mob::isRemoved), "The summons stay after the shield breaks");
            helper.assertTrue(other.isAlive() && !other.isRemoved(), "Unrelated mobs stay");
            helper.assertTrue(Math.abs(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - armor * (1 - DarkgoBalance.VULNERABLE_DEFENSE_REDUCTION)) < .01,
                    "Armor -20 % while vulnerable: " + boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR));
            helper.assertFalse(boss.doHurtTarget(player), "No attacks while vulnerable");
            // Weakened: all but WEAKENED_DAMAGE_REDUCTION goes through (magic ignores armor).
            float weak = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(helper.getLevel().damageSources().magic(), 50);
            helper.assertTrue(Math.abs(weak - boss.getHealth() - 50 * (1 - DarkgoBalance.WEAKENED_DAMAGE_REDUCTION)) < .01, "Weakened he takes 80 %: " + (weak - boss.getHealth()));
        });
        helper.runAtTickTime(5 + DarkgoBalance.LEGION_ASCEND_TICKS + 60 + DarkgoBalance.VULNERABLE_TICKS + 5, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE, "Back to normal, state " + boss.state());
            helper.assertTrue(Math.abs(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - armor) < .01, "Armor restored: " + boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR));
            helper.assertTrue(boss.onGround(), "On the ground");
            // Not weakened any more: DAMAGE_REDUCTION of a hit is shrugged off.
            float strong = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(helper.getLevel().damageSources().magic(), 50);
            float taken = strong - boss.getHealth();
            helper.assertTrue(Math.abs(taken - 50 * (1 - DarkgoBalance.DAMAGE_REDUCTION)) < .01, "Reduced by DAMAGE_REDUCTION: took " + taken);
            boss.discard();
            helper.assertTrue(summons.stream().allMatch(Mob::isRemoved), "Fight over: his summons go");
            other.discard(); player.discard();
            helper.succeed();
        });
    }

    // 2. Channel completed (30 s): lightning rains with no warning, then he comes down; no penalty; the summons stay.
    @GameTest(template = TEMPLATE, batch = "darkgo_2", timeoutTicks = 1100)
    public static void channelCompletesWithoutPenalty(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper);
        Darkgo boss = darkgo(helper);
        SmartZombie other = bystander(helper);
        other.setInvulnerable(true); // the rain hits any mob that is not his
        // 38 s of summons: keep them still so they do not wander off into the tests next door.
        helper.onEachTick(() -> boss.summons().forEach(m -> { if (!m.isNoAi()) m.setNoAi(true); }));
        double armor = boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        var summons = new ArrayList<Mob>();
        helper.runAtTickTime(5, boss::startLegion);
        helper.runAtTickTime(5 + DarkgoBalance.LEGION_ASCEND_TICKS + DarkgoBalance.LEGION_CHANNEL_TICKS - 5, () -> summons.addAll(boss.summons()));
        int end = 5 + DarkgoBalance.LEGION_ASCEND_TICKS + DarkgoBalance.LEGION_CHANNEL_TICKS;
        helper.runAtTickTime(end + 3, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.RAIN && boss.shieldUp(), "Lightning rain, shield still up: " + boss.state());
            // A rain bolt hits harder than a Tormenta bolt, and not his own summons.
            var target = helper.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(C + 20, 2, C + 20));
            target.setNoAi(true);
            target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100); target.setHealth(100);
            boss.rainBoltNow(target.position());
            helper.assertTrue(target.getHealth() <= 100 - DarkgoBalance.RAIN_DAMAGE + .01 && DarkgoBalance.RAIN_DAMAGE > DarkgoBalance.STORM_DAMAGE,
                    "Rain bolt damage " + (100 - target.getHealth()));
            target.discard();
        });
        helper.runAtTickTime(end + DarkgoBalance.RAIN_TICKS + 3, () -> {
            helper.assertTrue(!summons.isEmpty(), "There were summons");
            helper.assertTrue(summons.stream().anyMatch(m -> !m.isRemoved()), "The summons stay");
            helper.assertTrue(other.isAlive() && !other.isRemoved(), "Unrelated mobs stay");
            helper.assertTrue(boss.state() == Darkgo.State.DESCEND || boss.state() == Darkgo.State.IDLE, "Comes down, state " + boss.state());
            helper.assertTrue(!boss.shieldUp(), "Shield gone");
            helper.assertTrue(Math.abs(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - armor) < .01, "No defense penalty");
        });
        helper.runAtTickTime(end + DarkgoBalance.RAIN_TICKS + 60, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE && boss.onGround(), "Back on the ground fighting, state " + boss.state());
            boss.discard(); other.discard(); player.discard();
            helper.succeed();
        });
    }

    // 3. Refill: never more than 20 alive; when 7 or fewer remain, a new wave fills back up to 20.
    @GameTest(template = TEMPLATE, batch = "darkgo_3", timeoutTicks = 400)
    public static void wavesRefillUpToTheCap(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper);
        Darkgo boss = darkgo(helper);
        int[] max = {0};
        // Where each one came out: they walk away from there at once.
        var cracks = new java.util.HashMap<Integer, net.minecraft.world.phys.Vec3>();
        helper.onEachTick(() -> {
            max[0] = Math.max(max[0], boss.aliveSummons());
            for (Mob m : boss.summons()) cracks.putIfAbsent(m.getId(), m.position());
        });
        int firstWaveDone = 5 + DarkgoBalance.LEGION_ASCEND_TICKS + DarkgoBalance.LEGION_MAX_ALIVE * DarkgoBalance.LEGION_CRACK_INTERVAL
                + DarkgoBalance.LEGION_CRACK_TICKS + 4;
        int[] afterKill = {0};
        helper.runAtTickTime(5, boss::startLegion);
        helper.runAtTickTime(firstWaveDone, () -> {
            int alive = boss.aliveSummons();
            var center = helper.absolutePos(new BlockPos(C, 2, C));
            double far = 0;
            for (var at : cracks.values()) {
                double d = Math.sqrt(Math.pow(at.x - center.getX() - .5, 2) + Math.pow(at.z - center.getZ() - .5, 2));
                helper.assertTrue(d <= DarkgoBalance.LEGION_MAX_RADIUS + 1.5, "Cracks within 23 blocks, got " + d);
                far = Math.max(far, d);
            }
            helper.assertTrue(far > 16, "The wider area is used (farthest " + far + ")");
            helper.assertTrue(alive >= DarkgoBalance.LEGION_MAX_ALIVE - 2 && alive <= DarkgoBalance.LEGION_MAX_ALIVE, "First wave fills to the cap, got " + alive);
            // Kill all but 6 (at or under the refill threshold of 7).
            var list = new ArrayList<>(boss.summons());
            for (int i = 6; i < list.size(); i++) list.get(i).kill();
        });
        helper.runAtTickTime(firstWaveDone + 2, () -> afterKill[0] = boss.aliveSummons());
        helper.runAtTickTime(firstWaveDone + DarkgoBalance.LEGION_MAX_ALIVE * DarkgoBalance.LEGION_CRACK_INTERVAL + DarkgoBalance.LEGION_CRACK_TICKS + 6, () -> {
            helper.assertTrue(afterKill[0] <= DarkgoBalance.LEGION_REFILL_AT, "Down to the threshold, got " + afterKill[0]);
            int alive = boss.aliveSummons();
            helper.assertTrue(alive > afterKill[0] + 8, "A new wave refilled, got " + alive);
            helper.assertTrue(max[0] <= DarkgoBalance.LEGION_MAX_ALIVE, "Never more than the cap, peak " + max[0]);
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 4. Character armor: a full set lets through Netherite's damage / its factor (defense / 20: CheemsFroger 2.2x, Kannodi 2.4x).
    @GameTest(template = TEMPLATE, batch = "darkgo_4", timeoutTicks = 120)
    public static void characterArmorBeatsNetheriteByItsFactor(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.CHEEMSFROGER_HAT.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.CHEEMSFROGER_ROBE.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.CHEEMSFROGER_TROUSERS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.CHEEMSFROGER_BOOTS.get()));
        player.doTick();
        helper.runAfterDelay(70, () -> {   // past the fake player's spawn protection
            helper.assertTrue(CharacterArmorProtection.fullSet(player) == CharacterArmorProfile.CHEEMSFROGER, "Wears the CheemsFroger set");
            float raw = (float)DarkgoBalance.ATTACK_DAMAGE, before = player.getHealth();
            Darkgo boss = darkgo(helper);
            // cactus: reduced by armor, but not scaled by difficulty like mob attacks are (no mob causes it).
            player.hurt(helper.getLevel().damageSources().cactus(), raw);
            float taken = before - player.getHealth();
            float netherite = CombatRules.getDamageAfterAbsorb(raw, 20, 12);
            helper.assertTrue(Math.abs(taken - netherite / 2.2F) < .05F, "Takes Netherite's damage / 2.2: " + taken + " vs " + netherite);
            helper.assertTrue(CharacterArmorProfile.KANNODI.protection() > CharacterArmorProfile.CHEEMSFROGER.protection()
                    && CharacterArmorProfile.FRANCO.protection() > CharacterArmorProfile.CHEEMSFROGER.protection()
                    && Math.abs(CharacterArmorProfile.CHEEMSFROGER.protection() - 2.2) < 1e-9, "Cheems 2.2x (Aweonaso +2 per piece), the weakest; Kannodi the strongest");
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    private static ServerPlayer fighter(GameTestHelper helper, int x, int z) {
        var player = watcher(helper);
        player.setGameMode(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 90, 0);
        player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        player.setHealth(200);
        return player;
    }
    private static double speed(ServerPlayer p) { return p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED); }

    // 5. Duelo de Teclas: only survival players are picked; typed words are blocked, missed ones land; then he lets go.
    @GameTest(template = TEMPLATE, batch = "darkgo_5", timeoutTicks = 400)
    public static void duelBlocksTypedWordsAndHitsTheRest(GameTestHelper helper) {
        arena(helper);
        var creative = watcher(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true); // no melee or automatic abilities in the way
        double speed = speed(player);
        float[] health = {0};
        helper.runAtTickTime(70, () -> {   // past the fake players' spawn protection
            helper.assertTrue(boss.duelCandidates().contains(player) && !boss.duelCandidates().contains(creative), "Only survival players can be picked");
            helper.assertTrue(boss.startDuel(player), "Duel starts");
            helper.assertTrue(boss.state() == Darkgo.State.WINDUP, "Winds up first");
            helper.assertTrue(boss.anim() == net.smartgo.smartcraft.entity.DarkgoAnim.CHARGE_APPROACH, "Charging animation: " + boss.anim());
        });
        helper.runAtTickTime(70 + DarkgoBalance.DUEL_WINDUP_TICKS + 8, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.GUARD, "Dashed in, state " + boss.state());
            helper.assertTrue(boss.distanceTo(player) < 3, "Right in front of the player: " + boss.distanceTo(player));
            helper.assertTrue(speed(player) == 0, "The target is held in place");
            var words = boss.duelWords();
            int session = boss.duelSession();
            helper.assertTrue(words.size() == DarkgoBalance.DUEL_WORDS && words.stream().distinct().count() == words.size(), "Four different words " + words);
            boss.submitWord(player, session, 1, words.get(1));             // out of order: ignored
            boss.submitWord(player, session, 0, words.get(0).toUpperCase()); // right (case does not matter)
            boss.submitWord(creative, session, 1, words.get(1));           // not the target: ignored
            boss.submitWord(player, session, 1, "zzz");                    // wrong
            boss.submitWord(player, session + 1, 2, words.get(2));         // stale session: ignored
            boss.submitWord(player, session, 2, words.get(2));             // right
            health[0] = player.getHealth();                                // the 4th is never answered: time runs out
            helper.assertTrue(boss.state() == Darkgo.State.GUARD, "Still waiting for the last word");
            helper.assertTrue(boss.anim() == net.smartgo.smartcraft.entity.DarkgoAnim.SLOW_PUNCH, "The slow punch while typing: " + boss.anim());
        });
        helper.runAtTickTime(70 + DarkgoBalance.DUEL_WINDUP_TICKS + 8 + DarkgoBalance.DUEL_TYPE_TICKS + DarkgoBalance.DUEL_GRACE_TICKS + 8, () ->
                helper.assertTrue(boss.state() == Darkgo.State.CLASH, "Time ran out: the exchange starts, state " + boss.state()));
        helper.runAtTickTime(70 + DarkgoBalance.DUEL_WINDUP_TICKS + 8 + DarkgoBalance.DUEL_TYPE_TICKS + DarkgoBalance.DUEL_GRACE_TICKS
                + Darkgo.maxClashTicks(DarkgoBalance.DUEL_WORDS) + 10, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE, "Duel over, state " + boss.state());
            helper.assertTrue(boss.lastBlocked() == 2 && boss.lastHits() == 2, "2 blocked, 2 hits: " + boss.lastBlocked() + "/" + boss.lastHits());
            helper.assertTrue(player.getHealth() < health[0] && player.isAlive(), "The missed words hurt: " + health[0] + " -> " + player.getHealth());
            var moves = boss.duelMoves();
            // Time ran out: the slow punch lands first, then distinct single strikes (never a combo).
            helper.assertTrue(moves.size() == 4 && moves.get(0) == net.smartgo.smartcraft.entity.DarkgoAnim.SLOW_PUNCH
                    && moves.subList(1, 4).stream().allMatch(m -> m.strike) && moves.stream().distinct().count() == 4, "Slow punch, then varied strikes: " + moves);
            helper.assertTrue(boss.anim() == null, "Animation cleared");
            helper.assertTrue(speed(player) == speed, "The target is released");
            helper.assertFalse(boss.isNoGravity(), "Gravity back");
            boss.discard(); player.discard(); creative.discard();
            helper.succeed();
        });
    }

    // 6. The duel target leaves (disconnect, death...): the duel stops cleanly.
    @GameTest(template = TEMPLATE, batch = "darkgo_6", timeoutTicks = 200)
    public static void duelStopsWhenTheTargetLeaves(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true);
        helper.runAtTickTime(70, () -> helper.assertTrue(boss.startDuel(player), "Duel starts"));
        helper.runAtTickTime(70 + DarkgoBalance.DUEL_WINDUP_TICKS + 8, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.GUARD, "Typing, state " + boss.state());
            player.discard();
        });
        helper.runAtTickTime(70 + DarkgoBalance.DUEL_WINDUP_TICKS + 12, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE && boss.duelTarget() == null && !boss.isNoGravity(), "Back to normal, state " + boss.state());
            boss.discard();
            helper.succeed();
        });
    }

    private static float hp(net.minecraft.world.entity.LivingEntity e) { return e.getHealth(); }

    // 11. Normal fight: he walks around on his own with the aura walk (no chasing), pausing now and then.
    @GameTest(template = TEMPLATE, batch = "darkgo_11", timeoutTicks = 600)
    public static void wandersOnHisOwn(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper); // no target: no flight, no combo, only his own walking
        Darkgo boss = darkgo(helper);
        boss.holdAbilities(2000); // only the normal fight here
        int[] walking = {0}, standing = {0};
        Vec3[] start = {null};
        double[] farthest = {0};
        helper.runAtTickTime(70, () -> { start[0] = boss.position(); });
        StringBuilder seen = new StringBuilder();
        helper.onEachTick(() -> {
            if (start[0] == null) return;
            var a = boss.anim();
            if (a == net.smartgo.smartcraft.entity.DarkgoAnim.AURA_WALK_LEFT || a == net.smartgo.smartcraft.entity.DarkgoAnim.AURA_WALK_RIGHT) walking[0]++;
            else if (a == null && boss.state() == Darkgo.State.IDLE) standing[0]++;
            farthest[0] = Math.max(farthest[0], boss.position().distanceTo(start[0]));
            String k = boss.state() + "/" + (a == null ? "-" : a.name()); if (!seen.toString().endsWith(k + " ")) seen.append(k).append(" ");
        });
        helper.runAtTickTime(70 + 450, () -> {
            helper.assertTrue(walking[0] >= 20, "Walked with the aura walk: " + walking[0] + " ticks");
            helper.assertTrue(standing[0] >= DarkgoBalance.WANDER_PAUSE_MIN, "Paused to look around too: " + standing[0] + " ticks; " + seen);
            helper.assertTrue(farthest[0] > 2, "Actually went somewhere: " + farthest[0]);
            helper.assertTrue(boss.state() == Darkgo.State.IDLE || boss.state() == Darkgo.State.CALM, "No ability, no flight: " + boss.state());
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 12. Target too far away: he puts on an elytra, flies over and lands next to it, then takes the elytra off.
    @GameTest(template = TEMPLATE, batch = "darkgo_12", timeoutTicks = 400)
    public static void fliesToAFarTarget(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 22, C + 3);
        Darkgo boss = darkgo(helper);
        boss.holdAbilities(2000);
        boolean[] flew = {false};
        helper.runAtTickTime(70, () -> boss.setTarget(player));
        helper.onEachTick(() -> {
            if (boss.state() == Darkgo.State.FLY && boss.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.ELYTRA)
                    && boss.isNoGravity() && boss.getY() > helper.absolutePos(new BlockPos(C, 2, C)).getY() + 3) flew[0] = true;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(flew[0], "Flew up with the elytra");
            helper.assertTrue(boss.state() != Darkgo.State.FLY && boss.state() != Darkgo.State.FLY_UP && boss.state() != Darkgo.State.FLY_LAND, "Landed");
            double d = Math.sqrt(Mth.square(boss.getX() - player.getX()) + Mth.square(boss.getZ() - player.getZ()));
            helper.assertTrue(d < 5, "Next to the player: " + d);
            helper.assertTrue(boss.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty() && !boss.isNoGravity(), "Elytra off, gravity back");
            boss.discard(); player.discard();
        });
    }

    // 7. Tajo Fantasma: draws the sword, the cut runs along the warned line, hits who is on it and not who is beside it.
    @GameTest(template = TEMPLATE, batch = "darkgo_7", timeoutTicks = 300)
    public static void slashCutsAlongItsLine(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true);
        SmartZombie aside = helper.spawn(ModEntities.SMART_ZOMBIE.get(), new BlockPos(C + 4, 2, C + 6));
        aside.setNoAi(true); aside.setPersistenceRequired();
        // Off the line (3 blocks) but in front of where the dash ends: the big half-circle cut reaches it.
        SmartZombie past = helper.spawn(ModEntities.SMART_ZOMBIE.get(), new BlockPos(C + 17, 2, C + 3));
        past.setNoAi(true); past.setPersistenceRequired();
        int start = 70, aim = start + DarkgoBalance.SLASH_DRAW_TICKS + 1, cut = aim + DarkgoBalance.SLASH_AIM_TICKS;
        helper.runAtTickTime(start, () -> {
            helper.assertTrue(boss.start(Darkgo.Ability.SLASH), "Slash starts");
            helper.assertTrue(boss.state() == Darkgo.State.SLASH_DRAW, "Draws first");
        });
        helper.runAtTickTime(start + DarkgoBalance.SLASH_DRAW_ITEM_TICK + 2, () ->
                helper.assertTrue(boss.getMainHandItem().is(net.minecraft.world.item.Items.NETHERITE_SWORD), "Sword in hand"));
        helper.runAtTickTime(aim + 2, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.SLASH_AIM, "Aiming (warning on the ground), state " + boss.state());
            helper.assertTrue(hp(player) == 200, "Nothing hit yet while aiming");
        });
        helper.runAtTickTime(cut + 10, () -> {
            helper.assertTrue(hp(player) < 200, "The player on the line is cut");
            helper.assertTrue(hp(aside) == aside.getMaxHealth(), "The zombie 6 blocks off the line, far from the end, is not");
            helper.assertTrue(hp(past) < past.getMaxHealth(), "The big cut at the end reaches who dodged the line");
            helper.assertTrue(boss.getX() > helper.absolutePos(new BlockPos(C + 8, 2, C)).getX(), "He dashed through to the far end");
        });
        helper.runAtTickTime(cut + 12 + DarkgoBalance.SLASH_RECOVER_TICKS + 4, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE && boss.getMainHandItem().isEmpty(), "Sword put away, back to normal");
            boss.discard(); aside.discard(); past.discard(); player.discard();
            helper.succeed();
        });
    }

    // 8. Caída del Servidor: jumps next to the player, the landing hurts, rings of spikes follow.
    @GameTest(template = TEMPLATE, batch = "darkgo_8", timeoutTicks = 300)
    public static void leapLandsNextToAPlayerAndRaisesSpikes(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 10, C);
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true);
        int start = 70, land = start + DarkgoBalance.LEAP_CROUCH_TICKS + 1 + DarkgoBalance.LEAP_AIR_TICKS + 1;
        float[] before = {0};
        helper.runAtTickTime(start, () -> helper.assertTrue(boss.start(Darkgo.Ability.LEAP), "Leap starts"));
        helper.runAtTickTime(start + DarkgoBalance.LEAP_CROUCH_TICKS + DarkgoBalance.LEAP_AIR_TICKS / 2 + 1, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.LEAP_AIR, "In the air, state " + boss.state());
            helper.assertTrue(boss.getMainHandItem().is(net.minecraft.world.item.Items.NETHERITE_SWORD), "Jumps with the sword");
            helper.assertTrue(boss.getY() > player.getY() + 4, "High jump: " + (boss.getY() - player.getY()));
        });
        helper.runAtTickTime(land + 1, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.LEAP_LAND, "Landed, state " + boss.state());
            double dx = boss.getX() - player.getX(), dz = boss.getZ() - player.getZ();
            helper.assertTrue(Math.sqrt(dx * dx + dz * dz) <= DarkgoBalance.LEAP_LAND_OFFSET + .6, "Next to the player");
            helper.assertTrue(hp(player) < 200, "The landing hurts");
            helper.assertTrue(boss.pendingSpikes() > 20, "Rings of spikes coming: " + boss.pendingSpikes());
            helper.assertTrue(boss.getMainHandItem().isEmpty(), "The sword is stuck in the ground, not in his hand");
            before[0] = hp(player);
        });
        helper.runAtTickTime(land + DarkgoBalance.LEAP_LAND_TICKS + 4, () -> {
            // Landed next to the player: back to normal, or straight into the close-range combo.
            helper.assertTrue(boss.pendingSpikes() == 0 && (boss.state() == Darkgo.State.IDLE || boss.state() == Darkgo.State.COMBO_DASH || boss.state() == Darkgo.State.COMBO), "All spikes out, back to normal: " + boss.state());
            helper.assertTrue(boss.getMainHandItem().isEmpty(), "Sword pulled out and put away");
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 9. Tormenta: rises, five warned waves (one aimed at the player), comes back down.
    @GameTest(template = TEMPLATE, batch = "darkgo_9", timeoutTicks = 400)
    public static void stormWarnsThenStrikes(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        // AI on: a NoAI mob does not move by its velocity, so he could not rise (the start comes before any automatic ability).
        float[] start0 = {0};
        double ground = boss.getY();
        int start = 70, cast = start + DarkgoBalance.STORM_RISE_TICKS + 1;
        helper.runAtTickTime(start, () -> { start0[0] = hp(player); helper.assertTrue(boss.start(Darkgo.Ability.STORM), "Storm starts"); });
        helper.runAtTickTime(cast + 3, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.STORM_CAST && boss.getY() > ground + DarkgoBalance.STORM_HEIGHT - 1.5, "Up in the air casting");
            helper.assertTrue(boss.pendingBolts() > 0 && hp(player) == start0[0], "Marks warned, nothing struck yet");
        });
        int done = cast + (DarkgoBalance.STORM_WAVES - 1) * DarkgoBalance.STORM_WAVE_INTERVAL + DarkgoBalance.STORM_WARNING_TICKS + 2;
        helper.runAtTickTime(done + 2, () -> {
            helper.assertTrue(boss.pendingBolts() == 0, "Every bolt struck");
            helper.assertTrue(hp(player) < start0[0], "The aimed wave found the player standing still");
        });
        helper.runAtTickTime(done + 60, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.IDLE && boss.onGround() && !boss.isNoGravity(), "Back down, state " + boss.state());
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 10. Defense: most melee hits miss, both by dodging and by blocking with a shield; arrows are not defended.
    @GameTest(template = TEMPLATE, batch = "darkgo_10", timeoutTicks = 700)
    public static void meleeIsMostlyDodgedOrBlocked(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 4, C); // outside the combo's reach
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true);
        int trials = 24;
        int[] landed = {0}, dodged = {0}, shielded = {0};
        for (int i = 0; i < trials; i++) {
            int at = 70 + i * 22;
            helper.runAtTickTime(at, () -> {
                // Put the player back next to him (dodges move him around).
                player.moveTo(boss.getX() + 4, boss.getY(), boss.getZ(), 90, 0);
                float before = boss.getHealth();
                boolean hit = boss.hurt(helper.getLevel().damageSources().playerAttack(player), 5);
                if (hit && boss.getHealth() < before) landed[0]++;
                else if (boss.state() == Darkgo.State.DODGE) dodged[0]++;
                else if (boss.state() == Darkgo.State.SHIELD) {
                    shielded[0]++;
                    helper.assertTrue(boss.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD), "Shield in hand while blocking");
                }
            });
        }
        helper.runAtTickTime(70 + trials * 22 + 5, () -> {
            helper.assertTrue(landed[0] + dodged[0] + shielded[0] == trials, "Every hit accounted: " + landed[0] + "/" + dodged[0] + "/" + shielded[0]);
            helper.assertTrue(dodged[0] + shielded[0] >= 10 && landed[0] >= 1, "About 70 % miss: landed " + landed[0] + " of " + trials);
            helper.assertTrue(dodged[0] > 0 && shielded[0] > 0, "Both dodges and blocks: " + dodged[0] + "/" + shielded[0]);
            helper.assertTrue(boss.getOffhandItem().isEmpty() && boss.state() == Darkgo.State.IDLE, "Shield put away");
            float before = boss.getHealth();
            boss.invulnerableTime = 0;
            boss.hurt(helper.getLevel().damageSources().arrow(new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), player), player), 6);
            helper.assertTrue(boss.getHealth() < before, "Arrows are not dodged");
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 13. A player too close: a dash and one of the model's combos, blow by blow; then he calms down and takes hits.
    @GameTest(template = TEMPLATE, batch = "darkgo_13", timeoutTicks = 300)
    public static void comboWhenTooCloseThenCalm(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        boss.setNoAi(true); // the combo does not need the AI
        float[] health = {0};
        helper.runAtTickTime(70, () -> {   // past the fake player's spawn protection
            health[0] = player.getHealth();
            player.moveTo(boss.getX() + 2.6, boss.getY(), boss.getZ(), 90, 0);
        });
        helper.runAtTickTime(73, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.COMBO || boss.state() == Darkgo.State.COMBO_DASH, "Combo started, state " + boss.state());
            helper.assertTrue(boss.combo() != null && boss.combo().combo, "One of the combos: " + boss.combo());
        });
        helper.runAtTickTime(72 + DarkgoBalance.COMBO_DASH_MAX + 2, () -> {
            double d = Math.sqrt(Mth.square(boss.getX() - player.getX()) + Mth.square(boss.getZ() - player.getZ()));
            helper.assertTrue(d <= DarkgoBalance.COMBO_STAND + .3, "The dash ends right in front of the player: " + d);
        });
        // After the combo he stands a moment (no tired pose, no dodging: hits land) and walks on.
        boolean[] calmChecked = {false};
        helper.onEachTick(() -> {
            if (calmChecked[0] || boss.state() != Darkgo.State.CALM) return;
            calmChecked[0] = true;
            helper.assertTrue(player.getHealth() < health[0] - DarkgoBalance.COMBO_HIT_DAMAGE, "Several blows landed: " + health[0] + " -> " + player.getHealth());
            helper.assertTrue(boss.anim() == null, "Combo animation over");
            int landed = 0;
            for (int i = 0; i < 3; i++) {
                boss.invulnerableTime = 0;
                float before = boss.getHealth();
                if (boss.hurt(helper.getLevel().damageSources().playerAttack(player), 5) && boss.getHealth() < before) landed++;
            }
            helper.assertTrue(landed == 3, "Hits land right after the combo: " + landed + " of 3");
            player.moveTo(boss.getX() + 8, boss.getY(), boss.getZ(), 90, 0); // step back
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(calmChecked[0], "Calmed down after the combo");
            helper.assertTrue(boss.state() == Darkgo.State.IDLE, "Walking on, state " + boss.state());
            boss.discard(); player.discard();
        });
    }

    /** A pen of {@code block} around the boss's spot: walls 2 blocks away, {@code height} high, with a roof if asked. */
    private static void pen(GameTestHelper helper, net.minecraft.world.level.block.Block block, int height, boolean roof) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2;
            for (int y = 2; y < 2 + height; y++) if (wall) helper.setBlock(new BlockPos(C + x, y, C + z), block);
            if (roof) helper.setBlock(new BlockPos(C + x, 2 + height, C + z), block);
        }
    }

    // 14. Trapped in an open pen: he pillars up with stone like a player and jumps out.
    @GameTest(template = TEMPLATE, batch = "darkgo_14", timeoutTicks = 500)
    public static void pillarsOutOfAPen(GameTestHelper helper) {
        arena(helper);
        pen(helper, Blocks.STONE_BRICKS, 4, false);
        var player = fighter(helper, C + 9, C);
        Darkgo boss = darkgo(helper);
        boss.holdAbilities(2000);
        boolean[] pillared = {false};
        helper.runAtTickTime(70, () -> boss.setTarget(player));
        helper.onEachTick(() -> { if (boss.state() == Darkgo.State.PILLAR) pillared[0] = true; });
        helper.succeedWhen(() -> {
            helper.assertTrue(pillared[0], "Built up");
            int stone = 0;
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 2; y < 8; y++)
                if (helper.getBlockState(new BlockPos(C + x, y, C + z)).is(Blocks.STONE)) stone++;
            helper.assertTrue(stone >= 1, "Stone placed inside the pen: " + stone);
            var rel = helper.relativeVec(boss.position());
            helper.assertTrue(Math.abs(rel.x - (C + .5)) > 2.5 || Math.abs(rel.z - (C + .5)) > 2.5, "Out of the pen: " + rel);
            helper.assertTrue(boss.state() != Darkgo.State.PILLAR && boss.state() != Darkgo.State.RAGE, "Done climbing: " + boss.state());
            helper.assertTrue(helper.getBlockState(new BlockPos(C + 2, 3, C)).is(Blocks.STONE_BRICKS), "The pen is still there (no explosion)");
            boss.discard(); player.discard();
        });
    }

    // 15. Shut in a box with a roof: he gets angry, swells and blows it all up (no drops, bedrock stays), hurting who is near.
    @GameTest(template = TEMPLATE, batch = "darkgo_15", timeoutTicks = 500)
    public static void ragesOutOfABox(GameTestHelper helper) {
        arena(helper);
        pen(helper, Blocks.OBSIDIAN, 3, true);
        helper.setBlock(new BlockPos(C - 2, 3, C), Blocks.BEDROCK);
        var player = fighter(helper, C + 4, C);
        Darkgo boss = darkgo(helper);
        boss.holdAbilities(2000);
        boolean[] raged = {false};
        float[] health = {Float.MAX_VALUE};
        helper.runAtTickTime(70, () -> { boss.setTarget(player); health[0] = player.getHealth(); });
        helper.onEachTick(() -> { if (boss.state() == Darkgo.State.RAGE) raged[0] = true; });
        helper.succeedWhen(() -> {
            helper.assertTrue(raged[0] && boss.state() != Darkgo.State.RAGE, "Raged and exploded");
            helper.assertTrue(helper.getBlockState(new BlockPos(C, 5, C)).isAir() && helper.getBlockState(new BlockPos(C + 2, 3, C)).isAir(), "Roof and walls gone, obsidian too");
            helper.assertTrue(helper.getBlockState(new BlockPos(C - 2, 3, C)).is(Blocks.BEDROCK), "Bedrock stays");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, boss.getBoundingBox().inflate(8)).isEmpty(), "Nothing dropped");
            helper.assertTrue(player.getHealth() < health[0], "The blast hurt the player next to it");
            boss.discard(); player.discard();
        });
    }

    // 16. He gets worked up as he loses health in phase 1: calm at full health, fully agitated at the phase 2 threshold.
    @GameTest(template = TEMPLATE, batch = "darkgo_16", timeoutTicks = 40)
    public static void agitationGrowsThroughPhaseOne(GameTestHelper helper) {
        arena(helper);
        Darkgo boss = darkgo(helper);
        float max = boss.getMaxHealth();
        helper.assertTrue(max == (float)DarkgoBalance.MAX_HEALTH && boss.getHealth() == max, "Full health above vanilla's 1024 cap: " + boss.getHealth() + " / " + max);
        helper.assertTrue(boss.agitation() == 0, "Calm at full health: " + boss.agitation());
        boss.setHealth(max * (1 - 1 / 6F));
        helper.assertTrue(Math.abs(boss.agitation() - .5F) < .01, "Half way through phase 1: " + boss.agitation());
        boss.setHealth(max * 2 / 3F);
        helper.assertTrue(boss.agitation() > .99F, "Fully agitated at phase 2: " + boss.agitation());
        boss.setHealth(max * .2F);
        helper.assertTrue(boss.agitation() == 1, "Stays at most: " + boss.agitation());
        boss.discard();
        helper.succeed();
    }

    // ================================================================ phase 2
    private static boolean floorIntact(GameTestHelper helper) {
        for (int x = C - 12; x <= C + 12; x += 3) for (int z = C - 12; z <= C + 12; z += 3)
            if (!helper.getBlockState(new BlockPos(x, 1, z)).is(Blocks.STONE)) return false;
        return true;
    }
    private static double attr(Darkgo boss, net.minecraft.world.entity.ai.attributes.Attribute a) { return boss.getAttributeValue(a); }

    // 17. At 67 % health he stops everything (even up in the air during the Legión), comes down, kneels and roars: the
    //     wave throws back who is near, nothing hurts him meanwhile, the Legión's summons stay; then phase 2 stats.
    @GameTest(template = TEMPLATE, batch = "darkgo_17", timeoutTicks = 600)
    public static void transitionIntoPhaseTwo(GameTestHelper helper) {
        arena(helper);
        var player = watcher(helper);
        Darkgo boss = darkgo(helper);
        helper.onEachTick(() -> boss.summons().forEach(m -> { if (!m.isNoAi()) m.setNoAi(true); }));
        int[] summons = {0};
        double[] pigStart = {0};
        var pig = helper.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(C + 3, 2, C));
        // It must still be beside him when he roars: it cannot walk off (the roar's push still moves it).
        pig.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 20 * 60, 10, false, false));
        helper.runAtTickTime(5, boss::startLegion);
        helper.runAtTickTime(5 + DarkgoBalance.LEGION_ASCEND_TICKS + 40, () -> {
            summons[0] = boss.aliveSummons();
            helper.assertTrue(summons[0] > 0 && !boss.onGround(), "Channelling up in the air with summons");
            pigStart[0] = pig.position().distanceTo(boss.position().multiply(1, 0, 1).add(0, pig.getY(), 0));
            boss.setHealth(boss.getMaxHealth() * .6F);
        });
        int start = 5 + DarkgoBalance.LEGION_ASCEND_TICKS + 40;
        helper.runAtTickTime(start + 2, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.TRANSITION && boss.phase() == 2, "Transition: " + boss.state() + " phase " + boss.phase());
            helper.assertFalse(boss.shieldUp(), "The Legión is over");
            float hp = boss.getHealth();
            helper.assertFalse(boss.hurt(helper.getLevel().damageSources().playerAttack(player), 50), "Untouchable while transforming");
            helper.assertTrue(boss.getHealth() == hp, "No damage taken");
        });
        helper.runAtTickTime(start + Darkgo.maxTransitionTicks() + 2, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.TRANSITION, "Transition over: " + boss.state());
            helper.assertTrue(boss.onGround(), "On the ground");
            helper.assertTrue(boss.aliveSummons() == summons[0], "Summons stay: " + boss.aliveSummons() + " of " + summons[0]);
            helper.assertTrue(Math.abs(attr(boss, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - DarkgoBalance.P2_MOVEMENT_SPEED) < 1.0E-6, "Phase 2 speed");
            helper.assertTrue(Math.abs(attr(boss, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) - DarkgoBalance.P2_ATTACK_DAMAGE) < 1.0E-6, "Phase 2 damage");
            double pigNow = pig.position().distanceTo(boss.position().multiply(1, 0, 1).add(0, pig.getY(), 0));
            helper.assertTrue(pigNow > pigStart[0] + 1.5, "The roar threw the pig back: " + pigStart[0] + " -> " + pigNow);
            helper.assertFalse(boss.start(Darkgo.Ability.LEGION), "No Legión in phase 2");
            helper.assertTrue(floorIntact(helper), "No block broken");
            boss.discard(); pig.discard(); player.discard();
            helper.succeed();
        });
    }

    /** A boss already in phase 2 (transition done), abilities and combos held. */
    private static void phaseTwo(GameTestHelper helper, Darkgo boss, int at) {
        helper.runAtTickTime(at, () -> boss.setHealth(boss.getMaxHealth() * .6F));
        // From the end of the transition until the test is ready: no ability, no sequence of his own.
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] <= at + Darkgo.maxTransitionTicks() && boss.phase() >= 2 && boss.state() != Darkgo.State.TRANSITION) {
                boss.holdAbilities(5000); boss.holdCombos(5000);
            }
        });
    }

    // 18. Phase 2: he runs after a player and hits with sequences of blows (combos or chained strikes).
    @GameTest(template = TEMPLATE, batch = "darkgo_18", timeoutTicks = 500)
    public static void phaseTwoChasesAndPresses(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 12, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        float[] hp = {0};
        boolean[] ran = {false}, sequence = {false};
        double[] last = {Double.NaN, Double.NaN}, fastest = {0};
        helper.runAtTickTime(ready, () -> { boss.holdCombos(0); boss.setTarget(player); hp[0] = player.getHealth(); });
        helper.onEachTick(() -> {
            if (boss.anim() == net.smartgo.smartcraft.entity.DarkgoAnim.RUN) {
                ran[0] = true;
                // Running on the ground: never faster than a sprinting player (5.6 blocks/s, .28 a tick).
                if (boss.state() == Darkgo.State.IDLE && boss.onGround() && !Double.isNaN(last[0]))
                    fastest[0] = Math.max(fastest[0], Math.hypot(boss.getX() - last[0], boss.getZ() - last[1]));
            }
            last[0] = boss.getX(); last[1] = boss.getZ();
            if (boss.state() == Darkgo.State.COMBO && boss.sequence().size() >= 1) sequence[0] = true;
        });
        helper.runAtTickTime(ready + 200, () -> {
            helper.assertTrue(sequence[0], "Threw sequences");
            helper.assertTrue(ran[0] && fastest[0] > .15 && fastest[0] < .31, "Runs like a sprinting player: " + fastest[0] + " a tick");
            helper.assertTrue(player.getHealth() < hp[0] - DarkgoBalance.P2_BLOW_DAMAGE, "Blows landed: " + hp[0] + " -> " + player.getHealth());
            helper.assertTrue(boss.distanceTo(player) < 6, "Stays on top of him: " + boss.distanceTo(player));
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 19. Danza de las Sombras: four shadows in a cross, each dashing out (very wide strip, big half circle at the end):
    //     the player on the east arm is cut once, zombies in the corners are not; then arrows with Wither; they go.
    @GameTest(template = TEMPLATE, batch = "darkgo_19", timeoutTicks = 500)
    public static void danceOfShadows(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 7, C);
        Darkgo boss = darkgo(helper);
        SmartZombie behind = helper.spawn(ModEntities.SMART_ZOMBIE.get(), new BlockPos(C - 10, 2, C + 6));
        behind.setNoAi(true); behind.setPersistenceRequired();
        SmartZombie corner = helper.spawn(ModEntities.SMART_ZOMBIE.get(), new BlockPos(C + 6, 2, C + 6));
        corner.setNoAi(true); corner.setPersistenceRequired();
        // No burning in the sun: only the dance may touch them.
        for (SmartZombie z : java.util.List.of(behind, corner)) z.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 20 * 60));
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        float[] hp = {0}, zombie = {0, 0};
        boolean[] withered = {false}, arrows = {false};
        helper.runAtTickTime(ready, () -> {
            // Back in the middle (he ran at the player meanwhile): the cross is measured from there.
            var middle = helper.absolutePos(new BlockPos(C, 2, C));
            boss.moveTo(middle.getX() + .5, middle.getY(), middle.getZ() + .5);
            player.moveTo(boss.getX() + 7, boss.getY(), boss.getZ());
            helper.assertTrue(boss.start(Darkgo.Ability.SLASH), "Dance starts, state " + boss.state() + " phase " + boss.phase());
            helper.assertTrue(boss.state() == Darkgo.State.DANCE_STANCE && boss.shadowCount() == 4, "Stance with 4 shadows: " + boss.shadowCount());
            hp[0] = player.getHealth();
            zombie[0] = behind.getHealth();
            zombie[1] = corner.getHealth();
        });
        int dashes = ready + DarkgoBalance.DANCE_STANCE_TICKS + DarkgoBalance.DANCE_SLASH_IMPACT + 7;
        helper.runAtTickTime(ready + DarkgoBalance.DANCE_STANCE_TICKS + DarkgoBalance.DANCE_SLASH_IMPACT - 2, () ->
                helper.assertTrue(player.getHealth() == hp[0], "Nothing cut while they aim"));
        helper.runAtTickTime(dashes, () -> {
            // A mob hit: Minecraft scales it with the difficulty (Easy: half + 1); once, though several shadows cross him.
            helper.assertTrue(Math.abs(player.getHealth() - (hp[0] - (DarkgoBalance.DANCE_DAMAGE / 2 + 1))) < .01, "Cut once: " + hp[0] + " -> " + player.getHealth());
            helper.assertTrue(behind.getHealth() == zombie[0], "Off every arm, not cut: " + behind.getHealth());
            helper.assertTrue(corner.getHealth() == zombie[1], "Safe in the corner: " + zombie[1] + " -> " + corner.getHealth());
            helper.assertTrue(boss.state() == Darkgo.State.DANCE_RECOVER || boss.state() == Darkgo.State.IDLE || boss.state() == Darkgo.State.DANCE_SLASH, "He stays put: " + boss.state());
        });
        helper.onEachTick(() -> {
            if (!boss.shadowArrows().isEmpty()) arrows[0] = true;
            if (player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)) withered[0] = true;
        });
        int gone = dashes + DarkgoBalance.SHADOW_TICKS + 3;
        helper.runAtTickTime(gone, () -> {
            helper.assertTrue(arrows[0], "The shadows shot");
            helper.assertTrue(withered[0], "Dark arrows wither");
            helper.assertTrue(boss.shadowCount() == 0, "Shadows gone");
            helper.assertTrue(floorIntact(helper), "No block broken");
        });
        helper.runAtTickTime(gone + 110, () -> {
            helper.assertTrue(boss.shadowArrows().isEmpty(), "Their arrows are cleaned up");
            boss.discard(); player.discard(); behind.discard(); corner.discard();
            helper.succeed();
        });
    }

    // 20. Ruptura del Offline: the columns burst (one under the player), then he blinks in and brings the sword down.
    @GameTest(template = TEMPLATE, batch = "darkgo_20", timeoutTicks = 500)
    public static void offlineBreak(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C + 3);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        float[] hp = {0, 0};
        helper.runAtTickTime(ready, () -> {
            player.moveTo(boss.getX() + 8, boss.getY(), boss.getZ() + 3);
            helper.assertTrue(boss.start(Darkgo.Ability.BREAK), "Ruptura starts, state " + boss.state() + " phase " + boss.phase());
            helper.assertTrue(boss.state() == Darkgo.State.BREAK_CHARGE && boss.anim() == net.smartgo.smartcraft.entity.DarkgoAnim.OFFLINE_BREAK, "Charging");
            hp[0] = player.getHealth();
        });
        helper.runAtTickTime(ready + DarkgoBalance.BREAK_IMPACT + 2, () -> {
            helper.assertTrue(player.getHealth() <= hp[0] - DarkgoBalance.BREAK_COLUMN_DAMAGE + .01, "A column hit: " + hp[0] + " -> " + player.getHealth());
            hp[1] = player.getHealth();
        });
        int slam = ready + DarkgoBalance.BREAK_IMPACT + DarkgoBalance.BREAK_BLINK_DELAY + DarkgoBalance.SWORD_SLAM_IMPACT + 2;
        helper.runAtTickTime(slam, () -> {
            helper.assertTrue(boss.distanceTo(player) < 3.5, "He blinked next to him: " + boss.distanceTo(player));
            helper.assertTrue(player.getHealth() <= hp[1] - (DarkgoBalance.BREAK_SLAM_DAMAGE / 2 + 1) + .01, "The sword came down: " + hp[1] + " -> " + player.getHealth());
        });
        helper.runAtTickTime(slam + DarkgoBalance.BREAK_RECOVER_TICKS + 3, () -> {
            helper.assertTrue(boss.state() != Darkgo.State.BREAK_STRIKE && boss.state() != Darkgo.State.BREAK_CHARGE, "Over: " + boss.state());
            helper.assertTrue(floorIntact(helper), "No block broken");
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 21. Phase 2's round: he goes for the player, throws one sequence, and only then an ability.
    @GameTest(template = TEMPLATE, batch = "darkgo_21", timeoutTicks = 500)
    public static void phaseTwoHitsThenCasts(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 6, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        int[] sequenceAt = {-1}, abilityAt = {-1}, tick = {0};
        helper.runAtTickTime(ready, () -> { boss.holdCombos(0); boss.holdAbilities(0); });
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] <= ready) return;
            if (sequenceAt[0] < 0 && boss.state() == Darkgo.State.COMBO) sequenceAt[0] = tick[0];
            if (abilityAt[0] < 0 && boss.lastAbility() != null) abilityAt[0] = tick[0];
        });
        helper.runAtTickTime(ready + 200, () -> {
            helper.assertTrue(sequenceAt[0] > 0, "He went for the player");
            helper.assertTrue(abilityAt[0] > sequenceAt[0], "An ability after the sequence: " + sequenceAt[0] + " / " + abilityAt[0]);
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 22. Phase 2's round: a hunt that never lands (he cannot reach) still ends, and he casts.
    @GameTest(template = TEMPLATE, batch = "darkgo_22", timeoutTicks = 500)
    public static void phaseTwoHuntRunsOut(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 12, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        boolean[] sequence = {false};
        int[] tick = {0};
        // No blows this time (as if the player kept running): only the hunt's clock can end it.
        helper.runAtTickTime(ready, () -> { boss.holdAbilities(0); boss.holdCombos(5000); boss.huntNow(); });
        helper.onEachTick(() -> { if (++tick[0] > ready && boss.state() == Darkgo.State.COMBO) sequence[0] = true; });
        helper.runAtTickTime(ready + DarkgoBalance.P2_HUNT_TICKS - 20, () -> helper.assertTrue(boss.lastAbility() == null, "Still hunting"));
        helper.runAtTickTime(ready + DarkgoBalance.P2_HUNT_TICKS + 30, () -> {
            helper.assertFalse(sequence[0], "No sequence");
            helper.assertTrue(boss.lastAbility() != null, "The hunt ran out: an ability (" + boss.state() + ", phase " + boss.phase() + ", due " + boss.abilityDue()
                    + ", on ground " + boss.onGround() + ", " + boss.tickCount + " ticks old, player at " + boss.distanceTo(player) + ")");
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 23. Tajo de la Realidad: up in the sky, four guards in a cross 10 blocks out; one killed leaves a dome. The rings
    //     hurt who stands on the ground, not who is in the air. The cut kills everyone but the one under the dome;
    //     the guards' bodies go, no block changes, he comes back down.
    @GameTest(template = TEMPLATE, batch = "darkgo_23", timeoutTicks = 700)
    public static void realityCutSparesTheDome(GameTestHelper helper) {
        arena(helper);
        var safe = fighter(helper, C + 4, C);
        var grounded = fighter(helper, C - 6, C + 6);
        var jumping = fighter(helper, C + 6, C - 6);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1, up = ready + DarkgoBalance.RIFT_RISE_TICKS + 2;
        int cut = ready + DarkgoBalance.RIFT_RISE_TICKS + 1 + DarkgoBalance.RIFT_CHANNEL_TICKS;
        double[] ground = {0};
        // Fake players have no movement of their own: one stands, one is in the air (as if jumping) all along.
        helper.onEachTick(() -> { grounded.setOnGround(true); jumping.setOnGround(false); });
        helper.runAtTickTime(ready, () -> {
            // Back in the middle (he walks at the players meanwhile): the cross is measured from there.
            var middle = helper.absolutePos(new BlockPos(C, 2, C));
            boss.moveTo(middle.getX() + .5, middle.getY(), middle.getZ() + .5);
            ground[0] = boss.getY();
            helper.assertTrue(boss.start(Darkgo.Ability.RIFT), "Starts, state " + boss.state());
            helper.assertTrue(boss.state() == Darkgo.State.RIFT_RISE, "Rising");
        });
        helper.runAtTickTime(up, () -> {
            helper.assertTrue(boss.state() == Darkgo.State.RIFT_CHANNEL && boss.getY() > ground[0] + DarkgoBalance.RIFT_HEIGHT - 2, "Up in the sky channelling");
            var guards = boss.riftGuards();
            helper.assertTrue(guards.size() == 4, "Four guards: " + guards.size());
            var east = guards.stream().max(java.util.Comparator.comparingDouble(g -> g.getX())).get();
            helper.assertTrue(Math.abs(east.getX() - boss.getX() - DarkgoBalance.RIFT_GUARD_DISTANCE) < 1 && Math.abs(east.getZ() - boss.getZ()) < 1, "In a cross, 10 out");
            helper.assertTrue(east.isInvisible() && east.isNoAi(), "A hidden body");
            east.hurt(helper.getLevel().damageSources().playerAttack(safe), 100);
            safe.moveTo(east.getX(), east.getY(), east.getZ());
        });
        helper.runAtTickTime(up + 3, () -> helper.assertTrue(boss.domeCount() == 1 && boss.riftGuards().size() == 3, "A dome where it fell"));
        helper.runAtTickTime(cut - 5, () -> {
            helper.assertTrue(grounded.getHealth() < 200 && grounded.isAlive(), "The rings hit who stands: " + grounded.getHealth());
            helper.assertTrue(jumping.getHealth() == 200, "Not who is in the air: " + jumping.getHealth());
        });
        helper.runAtTickTime(cut + 3, () -> helper.assertTrue(grounded.isAlive() && jumping.isAlive(), "Nobody dies before the glass breaks"));
        helper.runAtTickTime(cut + DarkgoBalance.RIFT_KILL_DELAY_TICKS + 3, () -> {
            helper.assertTrue(grounded.isDeadOrDying() && jumping.isDeadOrDying(), "The cut kills who is out of the dome, once the glass breaks");
            helper.assertTrue(safe.isAlive() && safe.getHealth() > 100, "The dome saved him: " + safe.getHealth());
            helper.assertTrue(boss.riftGuards().isEmpty(), "Guards gone");
        });
        helper.runAtTickTime(cut + DarkgoBalance.RIFT_AFTER_TICKS + 110, () -> {
            helper.assertTrue(!boss.state().name().startsWith("RIFT") && boss.onGround(), "Back down: " + boss.state());
            var box = new net.minecraft.world.phys.AABB(boss.blockPosition()).inflate(20);
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, box).isEmpty(), "No body left");
            helper.assertTrue(floorIntact(helper), "No block changed");
            boss.discard(); safe.discard(); grounded.discard(); jumping.discard();
            helper.succeed();
        });
    }

    // 24. Tajo de la Realidad broken: the four guards killed, the portal collapses, nobody is cut; he falls and stays
    //     drained 7 s on the ground (does nothing, less armor, takes more damage), then fights again.
    @GameTest(template = TEMPLATE, batch = "darkgo_24", timeoutTicks = 700)
    public static void killingTheGuardsDrainsHim(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 6, C + 6);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1, up = ready + DarkgoBalance.RIFT_RISE_TICKS + 2;
        int cut = ready + DarkgoBalance.RIFT_RISE_TICKS + 1 + DarkgoBalance.RIFT_CHANNEL_TICKS;
        int[] landed = {-1}, tick = {0};
        double[] armor = {0}, where = {0, 0};
        helper.runAtTickTime(ready, () -> {
            armor[0] = boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
            helper.assertTrue(boss.start(Darkgo.Ability.RIFT), "Starts");
        });
        helper.runAtTickTime(up, () -> {
            for (var guard : boss.riftGuards()) guard.hurt(helper.getLevel().damageSources().playerAttack(player), 100);
        });
        helper.runAtTickTime(up + 2, () -> helper.assertTrue(boss.state() == Darkgo.State.RIFT_BROKEN && boss.riftGuards().isEmpty(), "Broken: " + boss.state()));
        helper.onEachTick(() -> {
            tick[0]++;
            if (landed[0] < 0 && boss.riftLanded()) { landed[0] = tick[0]; where[0] = boss.getX(); where[1] = boss.getZ(); }
            if (landed[0] > 0 && tick[0] == landed[0] + 20) {
                helper.assertTrue(boss.onGround() && boss.state() == Darkgo.State.RIFT_BROKEN, "Down on the ground, drained: " + boss.state() + " ground " + boss.onGround() + " y " + boss.getY());
                helper.assertTrue(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) < armor[0], "Less armor");
                // Damage that ignores armor: exactly 1.5 times.
                float before = boss.getHealth();
                boss.invulnerableTime = 0;
                boss.hurt(helper.getLevel().damageSources().magic(), 10);
                helper.assertTrue(Math.abs(before - boss.getHealth() - 10 * DarkgoBalance.RIFT_STUN_DAMAGE_TAKEN * (1 - DarkgoBalance.WEAKENED_DAMAGE_REDUCTION)) < .01, "Takes more damage: " + (before - boss.getHealth()));
            }
            if (landed[0] > 0 && tick[0] == landed[0] + DarkgoBalance.RIFT_STUN_TICKS - 5) {
                helper.assertTrue(boss.state() == Darkgo.State.RIFT_BROKEN, "Still drained: " + boss.state());
                helper.assertTrue(Math.abs(boss.getX() - where[0]) < .2 && Math.abs(boss.getZ() - where[1]) < .2, "Has not moved");
            }
            if (landed[0] > 0 && tick[0] == landed[0] + DarkgoBalance.RIFT_STUN_TICKS + 5) {
                helper.assertTrue(boss.state() != Darkgo.State.RIFT_BROKEN, "Back in the fight: " + boss.state());
                helper.assertTrue(boss.riftIsBroken(), "Never casts it again");
                helper.assertTrue(Math.abs(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR) - armor[0]) < 1.0E-6, "Armor back");
            }
        });
        helper.runAtTickTime(cut + 10, () -> {
            helper.assertTrue(landed[0] > 0 && tick[0] > landed[0] + DarkgoBalance.RIFT_STUN_TICKS + 5, "The drained spell was checked");
            helper.assertTrue(player.isAlive() && player.getHealth() == 200, "Nobody was cut: " + player.getHealth());
            boss.discard(); player.discard();
            helper.succeed();
        });
    }

    // 25. El Cubo won: into phase 3 he charges the cube; arrows break the four cores one window at a time; it blows up
    //     in his face, he falls, and phase 3 goes on (he never throws it, nobody dies).
    @GameTest(template = TEMPLATE, batch = "darkgo_25", timeoutTicks = 1200)
    public static void cubeBrokenBlowsUpOnHim(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        boolean[] seen = {false, false};
        helper.runAtTickTime(ready, () -> {
            boss.holdCombos(100000);
            boss.setHealth(boss.getMaxHealth() * .3F);
        });
        helper.onEachTick(() -> {
            if (boss.state() == Darkgo.State.CUBE_CHARGE) {
                seen[0] = true;
                if (boss.cubeExposed() < 0) boss.cubeExposeNow();
                int core = boss.cubeExposed();
                if (core < 0) return;
                Vec3 at = boss.cubeCore(core), out = net.smartgo.smartcraft.entity.DarkgoCube.face(core);
                var arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), player);
                arrow.setPos(at.add(out.scale(3)));
                arrow.setDeltaMovement(out.scale(-1.5));
                arrow.setNoGravity(true);
                helper.getLevel().addFreshEntity(arrow);
            }
            if (boss.state() == Darkgo.State.CUBE_LOST) seen[1] = true;
            if (seen[1] && boss.cubeIsDone() && boss.state() == Darkgo.State.IDLE) {
                helper.assertTrue(seen[0] && boss.cubeDestroyed() == 4, "Went through the charge, four cores broken");
                helper.assertTrue(boss.phase() == 3 && boss.onGround(), "Phase 3, down on the arena");
                helper.assertTrue(player.isAlive(), "Nobody died");
                boss.discard(); player.discard();
                helper.succeed();
            }
        });
    }

    // 26. El Cubo lost: the charge completes, he throws it on the arena and everyone fighting him dies, a totem in hand
    //     or not (the totem is not even used).
    @GameTest(template = TEMPLATE, batch = "darkgo_26", timeoutTicks = 900)
    public static void cubeThrownKillsEveryone(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = 5 + Darkgo.maxTransitionTicks() + 1;
        int[] thrown = {-1}, tick = {0};
        helper.runAtTickTime(ready, () -> { boss.holdCombos(100000); boss.setHealth(boss.getMaxHealth() * .3F); });
        helper.onEachTick(() -> {
            tick[0]++;
            if (thrown[0] < 0 && boss.state() == Darkgo.State.CUBE_CHARGE && boss.stateTicks() > 5) { boss.cubeFinishNow(); thrown[0] = tick[0]; }
            if (thrown[0] > 0 && tick[0] == thrown[0] + DarkgoBalance.CUBE_IMPACT_AT - 2) helper.assertTrue(player.isAlive(), "Alive until the impact");
            if (thrown[0] > 0 && tick[0] == thrown[0] + DarkgoBalance.CUBE_IMPACT_AT + DarkgoBalance.CUBE_KILL_WAVE_TICKS + 2) {
                helper.assertTrue(!player.isAlive(), "Executed");
                helper.assertTrue(boss.cubeIsDone(), "Done with the cube");
                boss.discard(); player.discard();
                helper.succeed();
            }
        });
    }

    // 27. Forcejeo: he rushes in and locks hands; mashing space wins; the winner's blow throws him back.
    @GameTest(template = TEMPLATE, batch = "darkgo_27", timeoutTicks = 900)
    public static void grappleWonByMashing(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = Math.max(80, 5 + Darkgo.maxTransitionTicks() + 1);
        double speed = speed(player);
        boolean[] started = {false}, hit = {false};
        float[] hp = {0};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == ready) {
                helper.assertTrue(boss.startGrapple(player), "Forcejeo starts");
                helper.assertTrue(boss.state() == Darkgo.State.GRAPPLE_WINDUP, "Winds up, state " + boss.state());
                started[0] = true;
            }
            if (!started[0]) return;
            if (boss.state() == Darkgo.State.GRAPPLE_LOCK) {
                helper.assertTrue(boss.distanceTo(player) < 2.5, "Hands locked up close: " + boss.distanceTo(player));
                helper.assertTrue(speed(player) == 0, "The player is held");
                helper.assertTrue(boss.grappleTarget() == player.getId(), "Synched target");
                float before = boss.getHealth();
                boss.hurt(player.damageSources().playerAttack(player), 4);
                helper.assertTrue(boss.getHealth() == before, "Both hands busy: the held player cannot hit him");
                boss.grapplePress(player, 3);
            }
            if (boss.state() == Darkgo.State.GRAPPLE_OPEN && !hit[0]) {
                helper.assertTrue(boss.grappleResult() == 1, "The player won");
                helper.assertTrue(speed(player) == speed, "Released");
                hp[0] = boss.getHealth();
                player.invulnerableTime = 0; boss.invulnerableTime = 0;
                boss.hurt(player.damageSources().playerAttack(player), 4);
                hit[0] = true;
                helper.assertTrue(boss.state() == Darkgo.State.GRAPPLE_FLUNG, "Thrown back, state " + boss.state());
                helper.assertTrue(boss.getHealth() < hp[0] - 10, "The blow lands hard: " + hp[0] + " -> " + boss.getHealth());
            }
            if (hit[0] && boss.state() == Darkgo.State.IDLE) {
                helper.assertTrue(boss.grappleLanded(), "Landed before getting up");
                helper.assertTrue(boss.distanceTo(player) > 4, "Far from the player: " + boss.distanceTo(player));
                helper.assertTrue(boss.grappleTarget() == -1 && !boss.isNoGravity(), "Clean");
                boss.discard(); player.discard();
                helper.succeed();
            }
            if (tick[0] > ready + 400) helper.fail("Stuck in " + boss.state());
        });
    }

    // 28. Forcejeo: without pressing, he wins, lets go and punches the player off their feet.
    @GameTest(template = TEMPLATE, batch = "darkgo_28", timeoutTicks = 900)
    public static void grappleLostWithoutPressing(GameTestHelper helper) {
        arena(helper);
        var player = fighter(helper, C + 8, C);
        Darkgo boss = darkgo(helper);
        phaseTwo(helper, boss, 5);
        int ready = Math.max(80, 5 + Darkgo.maxTransitionTicks() + 1);
        double speed = speed(player);
        boolean[] started = {false}, smashed = {false};
        java.util.List<String> seen = new java.util.ArrayList<>();
        float[] hp = {0};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == ready) { helper.assertTrue(boss.startGrapple(player), "Forcejeo starts"); started[0] = true; hp[0] = player.getHealth(); }
            if (!started[0]) return;
            if (boss.state() == Darkgo.State.GRAPPLE_SMASH) smashed[0] = true;
            if (smashed[0] && boss.state() == Darkgo.State.IDLE) {
                helper.assertTrue(boss.grappleResult() == -1, "He won");
                helper.assertTrue(player.getHealth() < hp[0], "Punched: " + hp[0] + " -> " + player.getHealth());
                helper.assertTrue(speed(player) == speed, "Released");
                boss.discard(); player.discard();
                helper.succeed();
            }
            if (started[0] && (seen.isEmpty() || !seen.get(seen.size() - 1).equals(boss.state().name()))) seen.add(boss.state().name() + "@" + tick[0]);
            if (tick[0] > ready + 400) helper.fail("Stuck in " + boss.state() + " " + seen + " phase " + boss.phase() + " hp " + player.getHealth());
        });
    }
}
