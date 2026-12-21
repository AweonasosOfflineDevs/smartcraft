package net.smartgo.smartcraft.gametest;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.smartgo.smartcraft.block.ModBlocks;
import net.smartgo.smartcraft.dimension.SmartDimensionTravel;
import net.smartgo.smartcraft.worldgen.*;
import net.smartgo.smartcraft.worldgen.SmartUndergroundDungeon.*;

/** Piso 3, Las Trampas: the plan fits every complex, and each trap and puzzle works in a generated Sapofuerte. */
@GameTestHolder("smartcraft_dungeon")
@PrefixGameTestTemplate(false)
public final class SapofuerteTrapGameTests {
    private static final long[] SEEDS = {5, 77, 9001, 123456, 42, 31337};

    /**
     * Every complex gets the traps (pits, bridge, arrows, mimics; arena, echo hall and rune lock when it has the halls
     * for them), Pisos 4-5 are DEEP_DROP lower, and nothing under Piso 3 reaches Piso 4, the wells or the exit ladder.
     */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 200)
    public static void trapPlanFitsEveryComplex(GameTestHelper helper) {
        int arenas = 0, echoes = 0, locks = 0;
        for (long seed : SEEDS) for (int descent : new int[] {0, 9}) {
            var base = SmartUndergroundDungeon.withDescent(SmartUndergroundDungeon.layout(seed), descent);
            var layout = SmartUndergroundDungeon.withDescent(SmartUndergroundDungeon.withDeep(SmartUndergroundDungeon.layout(seed)), descent);
            helper.assertTrue(SapofuerteTraps.plan(base) == null, "An old complex must keep the old Piso 3");
            for (int level = 0; level < SmartUndergroundDungeon.LEVELS; level++)
                helper.assertTrue(layout.floor(level) == base.floor(level) - (level > 2 ? SmartUndergroundDungeon.DEEP_DROP : 0),
                        "Floor " + level + " depth: " + layout.floor(level) + " vs " + base.floor(level));
            var plan = SapofuerteTraps.plan(layout);
            helper.assertTrue(plan != null, "No traps in a new complex");
            long pits = plan.spots().stream().filter(s -> s.kind() == SapofuerteTraps.Kind.PIT).count();
            helper.assertTrue(pits >= SapofuerteTraps.PITS - 1, "Seed " + seed + ": only " + pits + " pits");
            helper.assertTrue(plan.pushers().size() == 6, "Seed " + seed + ": no Puente de los Pistones");
            helper.assertTrue(plan.volleys().size() >= SapofuerteTraps.VOLLEYS - 1, "Seed " + seed + ": " + plan.volleys().size() + " arrow corridors");
            helper.assertTrue(plan.mimics().size() >= 2, "Seed " + seed + ": " + plan.mimics().size() + " mimics");
            if (plan.arena() != null) arenas++;
            if (plan.echo() != null) echoes++;
            if (plan.lock() != null) { locks++; helper.assertTrue(plan.lock().levers().size() == 4 && !plan.lock().gate().isEmpty(), "Broken rune lock"); }
            int piso4 = layout.floor(3) - layout.floor(2) + 9; // top of the highest Piso 4 hall, relative to Piso 3
            for (var box : plan.underground()) {
                helper.assertTrue(box.y1() > piso4, "Seed " + seed + ": a trap reaches Piso 4 (" + box + ")");
                for (var well : layout.wells()) if (well.level() >= 1 && well.level() <= 2)
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
                        helper.assertTrue(!box.contains(well.x() + dx, -3, well.z() + dz), "Seed " + seed + ": a trap cuts a well shaft");
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                    helper.assertTrue(!box.contains(SmartUndergroundDungeon.EXIT_X + dx, -3, SmartUndergroundDungeon.EXIT_Z + dz), "A trap cuts the exit ladder");
            }
            // Under Piso 3 still counts as Piso 3, in every rotation.
            for (var rotation : Rotation.values()) {
                var site = new Site(new BlockPos(1000, 60, -2000), rotation, layout);
                var box = plan.underground().get(0);
                var inside = new BlockPos((box.x1() + box.x2()) / 2, layout.floor(2) - 3, (box.z1() + box.z2()) / 2);
                helper.assertTrue(SmartUndergroundDungeon.levelAt(site, site.world(inside)) == 2, "A pit does not count as Piso 3");
            }
        }
        helper.assertTrue(arenas >= SEEDS.length && echoes >= SEEDS.length && locks >= SEEDS.length,
                "Halls missing: arenas " + arenas + ", echo halls " + echoes + ", locks " + locks + " of " + SEEDS.length * 2);
        helper.succeed();
    }

    // ================================================================== in a generated complex
    private record Found(ServerLevel level, Site site, SapofuerteTraps.Plan plan) {}
    private static Found found;
    /** The first Sapofuerte with the new plan far from the other tests' area (the same one in every run). */
    private static Found deepSite(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SmartDimensionTravel.SMART);
        if (found != null && found.level() == level) return found;
        for (int gx = 300; gx < 360; gx++) for (int gz = 300; gz < 360; gz++) {
            var site = SmartDungeonGeneration.site(level, gx, gz);
            if (site.isEmpty() || !site.get().layout().deep()) continue;
            return found = new Found(level, site.get(), SapofuerteTraps.plan(site.get().layout()));
        }
        throw new net.minecraft.gametest.framework.GameTestAssertException("No Sapofuerte with traps in the search area");
    }
    /** Generates and keeps loaded the chunks around a point, then runs the check a few ticks later. */
    private static void around(GameTestHelper helper, Found f, BlockPos centre, int radius, Consumer<List<ChunkPos>> then) {
        List<ChunkPos> forced = new ArrayList<>();
        var c = new ChunkPos(centre);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            f.level().getChunk(c.x + x, c.z + z);
            f.level().setChunkForced(c.x + x, c.z + z, true);
            forced.add(new ChunkPos(c.x + x, c.z + z));
        }
        helper.runAfterDelay(5, () -> { SapofuerteTraps.reset(f.level(), f.site()); then.accept(forced); });
    }
    private static void release(Found f, List<ChunkPos> forced) {
        SapofuerteTraps.unwatch(f.site());
        for (var c : forced) f.level().setChunkForced(c.x, c.z, false);
    }
    private static ServerPlayer player(Found f, String name, BlockPos feet) {
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(f.level(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), name));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0, 0);
        return player;
    }
    private static BlockPos w(Found f, BlockPos rel) { return SapofuerteTraps.world(f.site(), rel); }

    /** Fosa de Darkgocum: one tile drops the floor into a pit of Darkgocum with a ladder; the floor comes back. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 600, batch = "sapo_traps_pit")
    public static void pitTileDropsTheFloor(GameTestHelper helper) {
        var f = deepSite(helper);
        var drop = f.plan().drops().stream().filter(d -> d.triggers().size() == 1).findFirst().orElseThrow();
        var trigger = drop.triggers().iterator().next();
        around(helper, f, w(f, trigger), 1, forced -> {
            var level = f.level();
            var tile = w(f, trigger);
            helper.assertTrue(!level.getBlockState(tile).isAir(), "The trap tile is missing");
            helper.assertTrue(SapofuerteProtection.isProtected(level, tile, level.getBlockState(tile)), "The trap tile can be broken");
            helper.assertTrue(level.getBlockState(tile.below(6)).is(ModBlocks.DARKGOCUM.get()), "No Darkgocum in the pit: " + level.getBlockState(tile.below(6)));
            helper.assertTrue(SmartUndergroundDungeon.levelAt(f.site(), tile.below(3)) == SapofuerteTraps.LEVEL, "The pit is not Piso 3");
            // A neighbouring tile of the same trap does nothing; the trigger drops them all.
            var other = drop.tiles().stream().filter(t -> !t.equals(trigger)).findFirst().orElseThrow();
            var player = player(f, "fosa_test", w(f, other).above());
            helper.assertTrue(!SapofuerteTraps.trigger(level, f.site(), player), "A plain tile dropped the floor");
            player.moveTo(tile.getX() + 0.5, tile.getY() + 1, tile.getZ() + 0.5);
            helper.assertTrue(SapofuerteTraps.trigger(level, f.site(), player), "The trap tile did not drop the floor");
            for (var t : drop.tiles()) helper.assertTrue(level.getBlockState(w(f, t)).isAir(), "Tile still there after the drop");
            player.moveTo(tile.getX() + 0.5, tile.getY() + 8, tile.getZ() + 0.5);
            helper.runAfterDelay(SapofuerteTraps.DROP_OPEN + 10, () -> {
                for (var t : drop.tiles()) helper.assertTrue(!level.getBlockState(w(f, t)).isAir(), "The floor did not close again");
                release(f, forced);
                helper.succeed();
            });
        });
    }

    /** Cofre mímico: opening it blows up once (the chest and the maze survive); then it opens like a chest. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 400, batch = "sapo_traps_mimic")
    public static void mimicChestBlowsUpOnce(GameTestHelper helper) {
        var f = deepSite(helper);
        var rel = f.plan().mimics().iterator().next();
        around(helper, f, w(f, rel), 1, forced -> {
            var level = f.level();
            var chest = w(f, rel);
            helper.assertTrue(level.getBlockState(chest).is(Blocks.TRAPPED_CHEST), "No mimic chest: " + level.getBlockState(chest));
            helper.assertTrue(SapofuerteProtection.isProtected(level, chest, level.getBlockState(chest)), "A mimic can be broken to dodge it");
            var player = player(f, "mimico_test", chest.relative(Direction.NORTH).relative(Direction.NORTH));
            var hit = new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false);
            var first = net.minecraftforge.common.ForgeHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, chest, hit);
            helper.assertTrue(first.isCanceled() && SapofuerteTraps.fired(level, chest), "The mimic did not go off");
            helper.assertTrue(level.getBlockState(chest).is(Blocks.TRAPPED_CHEST), "The explosion took the chest");
            var second = net.minecraftforge.common.ForgeHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, chest, hit);
            helper.assertTrue(!second.isCanceled(), "A mimic goes off only once");
            release(f, forced);
            helper.succeed();
        });
    }

    /** Puente de los Pistones: a real piston thrusts and whoever stands beside it on the bridge is thrown off. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 600, batch = "sapo_traps_bridge")
    public static void bridgePistonsThrowPlayersOff(GameTestHelper helper) {
        var f = deepSite(helper);
        var pusher = f.plan().pushers().get(0);
        around(helper, f, w(f, pusher.tile()), 1, forced -> {
            var level = f.level();
            var tile = w(f, pusher.tile());
            helper.assertTrue(level.getBlockState(tile).is(ModBlocks.SMART_RUINED_METAL.get()), "No walkway: " + level.getBlockState(tile));
            helper.assertTrue(level.getBlockState(w(f, pusher.piston())).is(Blocks.PISTON), "No piston in the wall");
            var player = player(f, "puente_test", tile.above());
            player.setDeltaMovement(Vec3.ZERO);
            SapofuerteTraps.watch(f.site(), player);
            var push = f.site().rotation().rotate(pusher.push());
            boolean[] extended = {false};
            helper.succeedWhen(() -> {
                var piston = level.getBlockState(w(f, pusher.piston()));
                if (piston.is(Blocks.PISTON) && piston.getValue(PistonBaseBlock.EXTENDED)) extended[0] = true;
                var v = player.getDeltaMovement();
                helper.assertTrue(v.x * push.getStepX() + v.z * push.getStepZ() > 0.5, "Not thrown yet: " + v);
                helper.assertTrue(extended[0], "The piston never thrust");
                release(f, forced);
            });
        });
    }

    /** Pasillo de Flechas: pulling the tripwire makes the wall dispensers fire a volley. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 400, batch = "sapo_traps_volley")
    public static void tripwireFiresAVolley(GameTestHelper helper) {
        var f = deepSite(helper);
        var volley = f.plan().volleys().get(0);
        var wire = volley.wire().get(1);
        around(helper, f, w(f, wire), 1, forced -> {
            var level = f.level();
            var at = w(f, wire);
            helper.assertTrue(level.getBlockState(at).is(Blocks.TRIPWIRE), "No tripwire: " + level.getBlockState(at));
            for (var s : volley.shooters()) helper.assertTrue(level.getBlockState(w(f, s.pos())).is(Blocks.DISPENSER), "Missing dispenser");
            var player = player(f, "flechas_test", at);
            SapofuerteTraps.watch(f.site(), player);
            level.setBlock(at, level.getBlockState(at).setValue(TripWireBlock.POWERED, true), 3);
            helper.succeedWhen(() -> {
                int arrows = level.getEntitiesOfClass(Arrow.class, new AABB(at).inflate(6)).size();
                helper.assertTrue(arrows >= 4, "Only " + arrows + " arrows");
                for (var a : level.getEntitiesOfClass(Arrow.class, new AABB(at).inflate(8))) a.discard();
                release(f, forced);
            });
        });
    }

    /** El Foso: the mosaic drops into the arena; three waves; then the metal wall and the iron trapdoor open. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 2400, batch = "sapo_traps_arena")
    public static void arenaWavesThenTheWayOut(GameTestHelper helper) {
        var f = deepSite(helper);
        var arena = f.plan().arena();
        helper.assertTrue(arena != null, "This complex has no arena");
        var mosaic = f.plan().drops().get(arena.drop());
        around(helper, f, w(f, arena.hatch()), 2, forced -> {
            var level = f.level();
            var player = player(f, "foso_test", w(f, mosaic.tiles().get(0)).above());
            helper.assertTrue(SapofuerteTraps.trigger(level, f.site(), player), "The mosaic did not drop");
            var centre = w(f, arena.spawns().get(0));
            player.moveTo(centre.getX() + 0.5, centre.getY(), centre.getZ() + 0.5);
            SapofuerteTraps.watch(f.site(), player);
            var box = new AABB(centre).inflate(16);
            int[] waves = {0}; boolean[] fighting = {false};
            // Checked every tick until it holds: the players win every wave at once.
            helper.succeedWhen(() -> {
                var mobs = level.getEntitiesOfClass(Mob.class, box, m -> m.getTags().contains("smartcraft_sapofuerte_foso"));
                if (!mobs.isEmpty() && !fighting[0]) { fighting[0] = true; waves[0]++; }
                if (!mobs.isEmpty()) mobs.forEach(Mob::discard); else fighting[0] = false;
                helper.assertTrue(waves[0] >= SapofuerteTraps.WAVES, "Waves so far: " + waves[0]);
                helper.assertTrue(SapofuerteTraps.arenaPhase(f.site()) == 9, "Not cleared yet");
                for (var g : arena.gate()) helper.assertTrue(level.getBlockState(w(f, g)).isAir(), "The way out is still shut");
                helper.assertTrue(level.getBlockState(w(f, arena.hatch())).getValue(TrapDoorBlock.OPEN), "The trapdoor did not open");
                release(f, forced);
            });
        });
    }

    /** Cerradura de las Cuatro Runas: a wrong lever puts them all down; the right order opens the well room. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200, batch = "sapo_traps_lock")
    public static void runeLeversOpenTheWell(GameTestHelper helper) {
        var f = deepSite(helper);
        var lock = f.plan().lock();
        helper.assertTrue(lock != null, "This complex has no rune lock");
        var level = f.level();
        List<ChunkPos> forced = new ArrayList<>();
        for (var lever : lock.levers()) { var c = new ChunkPos(w(f, lever)); level.getChunk(c.x, c.z); level.setChunkForced(c.x, c.z, true); forced.add(c); }
        for (var g : lock.gate()) { var c = new ChunkPos(w(f, g)); level.getChunk(c.x, c.z); level.setChunkForced(c.x, c.z, true); forced.add(c); }
        var player = player(f, "runas_test", w(f, lock.levers().get(0)));
        SapofuerteTraps.watch(f.site(), player);
        helper.runAfterDelay(5, () -> {
            for (var g : lock.gate()) helper.assertTrue(level.getBlockState(w(f, g)).is(ModBlocks.SMART_RUINED_METAL.get()), "The well room starts open");
            setLever(level, w(f, lock.levers().get(1)), true);
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(!level.getBlockState(w(f, lock.levers().get(1))).getValue(LeverBlock.POWERED), "A wrong lever stayed up");
                for (int k = 0; k < 4; k++) { int lever = k; helper.runAfterDelay(10L * (k + 1), () -> setLever(level, w(f, lock.levers().get(lever)), true)); }
                helper.runAfterDelay(60, () -> helper.succeedWhen(() -> {
                    for (var g : lock.gate()) helper.assertTrue(level.getBlockState(w(f, g)).isAir(), "The well room did not open");
                    for (var lever : lock.levers()) setLever(level, w(f, lever), false);
                    release(f, forced);
                }));
            });
        });
    }
    private static void setLever(ServerLevel level, BlockPos pos, boolean on) {
        var s = level.getBlockState(pos);
        if (s.is(Blocks.LEVER)) level.setBlock(pos, s.setValue(LeverBlock.POWERED, on), 3);
    }

    /** Sala del Eco: the bells ring five notes; stepping the plates in that order opens the cage. */
    @GameTest(template = "test/ritual_empty", timeoutTicks = 1200, batch = "sapo_traps_echo")
    public static void echoSequenceOpensTheCage(GameTestHelper helper) {
        var f = deepSite(helper);
        var echo = f.plan().echo();
        helper.assertTrue(echo != null, "This complex has no echo hall");
        around(helper, f, w(f, echo.plates().get(1)), 1, forced -> {
            var level = f.level();
            for (var b : echo.bells()) helper.assertTrue(level.getBlockState(w(f, b)).is(Blocks.BELL), "Missing bell");
            for (var c : echo.cage()) helper.assertTrue(level.getBlockState(w(f, c)).is(ModBlocks.SMART_RUINED_METAL.get()), "The cage starts open");
            var player = player(f, "eco_test", w(f, echo.plates().get(0)));
            var neutral = new BlockPos[] {w(f, echo.plates().get(0))};
            // Find a tile of the hall that is not a plate: next to plate 0, away from the bells.
            var p0 = w(f, echo.plates().get(0)); var b0 = w(f, echo.bells().get(0));
            neutral[0] = p0.offset(Integer.signum(p0.getX() - b0.getX()), 0, Integer.signum(p0.getZ() - b0.getZ()));
            player.moveTo(neutral[0].getX() + 0.5, neutral[0].getY(), neutral[0].getZ() + 0.5);
            SapofuerteTraps.watch(f.site(), player);
            helper.runAfterDelay(30 + SapofuerteTraps.ECHO_NOTE * (SapofuerteTraps.ECHO_LENGTH + 1) + 10, () -> {
                helper.assertTrue(SapofuerteTraps.echoState(f.site()) == 2, "The bells did not finish: " + SapofuerteTraps.echoState(f.site()));
                int[] seq = SapofuerteTraps.echoSequence(f.site());
                for (int k = 0; k < seq.length; k++) {
                    var plate = w(f, echo.plates().get(seq[k]));
                    helper.runAfterDelay(8L * k + 2, () -> player.moveTo(plate.getX() + 0.5, plate.getY(), plate.getZ() + 0.5));
                    helper.runAfterDelay(8L * k + 6, () -> player.moveTo(neutral[0].getX() + 0.5, neutral[0].getY(), neutral[0].getZ() + 0.5));
                }
                helper.runAfterDelay(8L * seq.length + 10, () -> helper.succeedWhen(() -> {
                    helper.assertTrue(SapofuerteTraps.echoState(f.site()) == 3, "Not solved: " + SapofuerteTraps.echoState(f.site()));
                    for (var c : echo.cage()) helper.assertTrue(level.getBlockState(w(f, c)).isAir(), "The cage did not open");
                    release(f, forced);
                }));
            });
        });
    }
}
