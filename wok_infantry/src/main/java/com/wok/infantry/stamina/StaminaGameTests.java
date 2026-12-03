package com.wok.infantry.stamina;

import com.mojang.authlib.GameProfile;
import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.battle.SquadCallsign;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.wok.infantry.config.InfantryServerConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Server-object coverage for jump drain and persistence across a replacement player entity. */
@GameTestHolder(WokInfantryMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StaminaGameTests {
    @GameTest(templateNamespace = WokInfantryMod.MOD_ID, template = "wok_empty", timeoutTicks = 100)
    public static void manualWoodland(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var commands = server.getCommands();
        var areas = WoodlandAreas.get(level);
        String name = "test_" + UUID.randomUUID();
        BlockPos corner = new BlockPos(-20, 100, -20);
        try {
            commands.performPrefixedCommand(source, "woodland add " + name + " -10 110 -10 -20 100 -20");
            helper.assertTrue(name.equals(areas.containing(corner)), "command and reversed corners");
            helper.assertFalse(areas.add(name, corner, corner), "duplicate name");
            var copy = WoodlandAreas.load(areas.save(new CompoundTag()));
            helper.assertTrue(name.equals(copy.containing(corner.offset(10, 10, 10))), "saved inclusive upper bound");
            helper.assertTrue(copy.containing(corner.below()) == null, "vertical boundary");
            WoodlandAccess access = new WoodlandAccess();
            helper.assertTrue(access.contains(level, corner), "manual region overrides terrain");
            long revision = areas.revision();
            commands.performPrefixedCommand(source, "woodland remove " + name);
            helper.assertTrue(areas.containing(corner) == null && areas.revision() != revision, "remove invalidates cache");
        } finally {
            areas.remove(name);
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = WokInfantryMod.MOD_ID, template = "wok_empty", timeoutTicks = 100)
    public static void actualWoodland(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).atY(level.getMaxBuildHeight() - 32);
        var original = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        var leaves = Blocks.OAK_LEAVES.defaultBlockState();
        var log = Blocks.OAK_LOG.defaultBlockState();
        java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> put = (pos, state) -> {
            original.putIfAbsent(pos, level.getBlockState(pos));
            level.setBlock(pos, state, 18);
        };
        try {
            for (int i = 0; i < 79; i++) put.accept(origin.offset(i % 10 - 5, 2, i / 10 - 4), leaves);
            for (int i = 0; i < 11; i++) put.accept(origin.above(i + 3), log);
            put.accept(origin.offset(12, 0, 1), leaves);
            put.accept(origin.above(26), log);
            put.accept(origin.below(4), log);
            var sparse = WoodlandScan.scan(level, origin);
            helper.assertTrue(sparse.leaves() == 79 && sparse.logs() == 11, "exclude corners and vertical overflow");
            BlockPos edge = origin.offset(12, -3, 0);
            put.accept(edge, leaves);
            helper.assertFalse(WoodlandScan.scan(level, origin).wooded(), "both thresholds required");
            put.accept(origin.above(25), log);
            helper.assertTrue(WoodlandScan.scan(level, origin).wooded(), "inclusive thresholds and cylinder edges");
            put.accept(edge, Blocks.AIR.defaultBlockState());
            helper.assertFalse(WoodlandScan.scan(level, origin).wooded(), "vegetation removal");
            int scans = 0;
            for (int i = 0; i < 100; i++) if (WoodlandAccess.tryScan(level, origin) != null) scans++;
            helper.assertTrue(scans == 1, "one server-wide scan per tick");
            // Keep every intersecting section non-empty without reaching the leaf threshold.
            for (int x = -12; x <= 12; x++) {
                if (x != -12 && ((origin.getX() + x) & 15) != 0) continue;
                for (int z = -12; z <= 12; z++) {
                    if (z != -12 && ((origin.getZ() + z) & 15) != 0) continue;
                    for (int y : new int[]{-3, 0, 16}) put.accept(origin.offset(x, y, z), log);
                }
            }
            helper.assertTrue(WoodlandScan.scan(level, origin).visited() == 441 * 29, "full cylinder bound");
        } finally {
            original.forEach((pos, state) -> level.setBlock(pos, state, 18));
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = WokInfantryMod.MOD_ID, template = "wok_empty", timeoutTicks = 100)
    public static void woodlandRangerBonuses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(ForestRanger.isRanger(Faction.BLUE, "gehenna_jager", SquadCallsign.DELTA), "rangers");
        helper.assertFalse(ForestRanger.isRanger(Faction.BLUE, "gehenna_jager", SquadCallsign.ALPHA), "ordinary squad");
        helper.assertFalse(ForestRanger.isRanger(Faction.BLUE, "default", SquadCallsign.DELTA), "other formation");
        helper.assertFalse(ForestRanger.isRanger(Faction.RED, "gehenna_jager", SquadCallsign.DELTA), "other side");
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "ranger-test"));
        player.setHealth(10);
        double base = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ForestRanger effect = new ForestRanger();
        for (int i = 0; i < 19; i++) {
            helper.assertTrue(effect.tick(player, true) == 1.25F, "recovery multiplier");
        }
        helper.assertTrue(player.getHealth() == 10, "no early healing");
        helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - base * 1.12) < 1e-7,
                "speed must not stack");
        helper.assertTrue(effect.tick(player, false) == 1 && player.getAttributeValue(Attributes.MOVEMENT_SPEED) == base,
                "leave woodland");
        effect.tick(player, true);
        helper.assertTrue(player.getHealth() == 10, "exit resets healing progress");
        for (int i = 1; i < 40; i++) effect.tick(player, true);
        helper.assertTrue(player.getHealth() == 12, "one health point per second");
        helper.succeed();
    }

    private StaminaGameTests() {
    }

    @GameTest(templateNamespace = WokInfantryMod.MOD_ID,
            template = "wok_empty", timeoutTicks = 100)
    public static void startingAMantleExhaustsBothPools(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "mantle-player"));
        player.setGameMode(GameType.SURVIVAL);
        new StaminaState(72, 48).save(player);
        helper.assertTrue(StaminaEvents.canAffordMantle(player), "enough leg stamina to climb");
        StaminaEvents.onMantleStarted(player);
        helper.assertTrue(StaminaState.load(player).equals(new StaminaState(0, 0, true)),
                "the climb must exhaust both pools and lock sprint");
        helper.assertTrue(!StaminaEvents.canAffordMantle(player), "exhaustion prevents another climb");
        helper.succeed();
    }

    @GameTest(templateNamespace = WokInfantryMod.MOD_ID,
            template = "wok_empty", timeoutTicks = 100)
    public static void jumpDrainPersistsAndCopiesAcrossRespawn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        UUID playerId = UUID.nameUUIDFromBytes("stamina-jump-player".getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
        ServerPlayer original = new ServerPlayer(level.getServer(), level,
                new GameProfile(playerId, "stamina-jump-player"));
        original.setGameMode(GameType.SURVIVAL);
        StaminaState.full().save(original);

        StaminaState afterJump = StaminaEvents.consumeJump(original);
        float expectedLegs = StaminaMath.drain(StaminaRules.MAX_STAMINA,
                InfantryServerConfig.legJumpCost());
        helper.assertTrue(Float.compare(afterJump.arms(), StaminaRules.MAX_STAMINA) == 0,
                "跳跃不得消耗手部体力");
        helper.assertTrue(Float.compare(afterJump.legs(), expectedLegs) == 0,
                "跳跃必须按服务端配置消耗腿部体力");
        helper.assertTrue(StaminaState.load(original).equals(afterJump),
                "跳跃后的双池必须立即写入玩家持久化 NBT");

        ServerPlayer replacement = new ServerPlayer(level.getServer(), level,
                new GameProfile(playerId, "stamina-respawn-player"));
        StaminaState.copy(original, replacement);
        helper.assertTrue(StaminaState.load(replacement).equals(afterJump),
                "玩家实体替换时必须保留手部和腿部体力");
        helper.succeed();
    }

    @GameTest(templateNamespace = WokInfantryMod.MOD_ID,
            template = "wok_empty", timeoutTicks = 100)
    public static void sprintDrainUsesServerPositionSamples(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        UUID playerId = UUID.nameUUIDFromBytes("stamina-sprint-player".getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                new GameProfile(playerId, "stamina-sprint-player"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(0.0D, 1.0D, 0.0D);
        player.setSprinting(true);
        StaminaState.full().save(player);

        StaminaEvents.onPlayerTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));
        player.setPos(0.14D, 1.0D, 0.0D);
        player.setSprinting(true);
        StaminaEvents.onPlayerTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));

        StaminaState afterSprintTick = StaminaState.load(player);
        float expectedLegs = StaminaMath.drain(StaminaRules.MAX_STAMINA,
                InfantryServerConfig.legSprintDrainPerTick());
        helper.assertTrue(Float.compare(afterSprintTick.arms(), StaminaRules.MAX_STAMINA) == 0,
                "疾跑不得消耗手部体力");
        helper.assertTrue(Float.compare(afterSprintTick.legs(), expectedLegs) == 0,
                "服务端位置采样检测到疾跑后必须消耗腿部体力");
        helper.succeed();
    }
}
