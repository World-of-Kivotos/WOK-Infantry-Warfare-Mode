package com.wok.commandersupport.cluster;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.registry.CommanderSupportEntities;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * In-game test command for the cluster bomb strike, so a test save can see the thing without
 * being a commander in a live battle:
 *
 * <pre>
 * /wokcs test bomblet &lt;位置&gt; [fallTicks]
 * /wokcs test strike &lt;位置&gt; [speed] [waves] [fallTicks]
 * </pre>
 *
 * <p>The position uses vanilla coordinates ({@link Vec3Argument}), so {@code ~ ~ ~} and
 * {@code ^ ^ ^} work exactly as they do everywhere else. A plain number argument type rejects
 * them - that was the "应该为双精度浮点型" error of 0.1.0-beta.5.</p>
 *
 * <p>It spawns exactly the entities the support provider spawns, from the same plan (the call id
 * is random, so every run draws a fresh pattern). What it does <em>not</em> do is go through the
 * support framework: no commander, no cooldown, no faction, no map entry and no task, so the
 * mission-cancel path ({@code abandon}) is not exercised here. Testing that still needs a real
 * call from the tactical map.</p>
 */
@Mod.EventBusSubscriber(modid = WokCommanderSupportMod.MOD_ID)
public final class ClusterTestCommand {
    /** Same level the core's admin commands use. */
    private static final int PERMISSION_LEVEL = 2;
    private static final int MAX_FALL_TICKS = 400;

    private ClusterTestCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(root());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root() {
        return Commands.literal("wokcs")
                .then(Commands.literal("test")
                        .requires(source -> source.hasPermission(PERMISSION_LEVEL))
                        .then(bombletBranch())
                        .then(strikeBranch()));
    }

    /** {@code bomblet <位置> [fallTicks]} - one bomb, the smallest smoke test. */
    private static LiteralArgumentBuilder<CommandSourceStack> bombletBranch() {
        return Commands.literal("bomblet")
                .then(Commands.argument("pos", Vec3Argument.vec3())
                        .executes(context -> bomblet(context, 20))
                        .then(Commands.argument("fallTicks",
                                        IntegerArgumentType.integer(1, MAX_FALL_TICKS))
                                .executes(context -> bomblet(context,
                                        IntegerArgumentType.getInteger(context, "fallTicks")))));
    }

    /** {@code strike <位置> [speed] [waves] [fallTicks]} - the whole pattern. */
    private static LiteralArgumentBuilder<CommandSourceStack> strikeBranch() {
        return Commands.literal("strike")
                .then(Commands.argument("pos", Vec3Argument.vec3())
                        .executes(context -> strike(context, 1.0D, ClusterBomb.WAVES,
                                ClusterBomb.FALL_TICKS))
                        .then(speedArgument()));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Double> speedArgument() {
        return Commands.argument("speed", DoubleArgumentType.doubleArg(0.05D, 20.0D))
                .executes(context -> strike(context,
                        DoubleArgumentType.getDouble(context, "speed"),
                        ClusterBomb.WAVES, ClusterBomb.FALL_TICKS))
                .then(wavesArgument());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> wavesArgument() {
        return Commands.argument("waves", IntegerArgumentType.integer(1, ClusterBomb.WAVES))
                .executes(context -> strike(context,
                        DoubleArgumentType.getDouble(context, "speed"),
                        IntegerArgumentType.getInteger(context, "waves"),
                        ClusterBomb.FALL_TICKS))
                .then(fallTicksArgument());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> fallTicksArgument() {
        return Commands.argument("fallTicks", IntegerArgumentType.integer(1, MAX_FALL_TICKS))
                .executes(context -> strike(context,
                        DoubleArgumentType.getDouble(context, "speed"),
                        IntegerArgumentType.getInteger(context, "waves"),
                        IntegerArgumentType.getInteger(context, "fallTicks")));
    }

    /** Schedules {@code waves} batches of four bomblets over the given point. */
    private static int strike(CommandContext<CommandSourceStack> context, double speed, int waves,
                              int fallTicks) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 point = Vec3Argument.getVec3(context, "pos");
        UUID callId = UUID.randomUUID();
        int fall = Math.max(1, (int) Math.round(fallTicks / speed));
        int interval = Math.max(1, (int) Math.round(ClusterBomb.WAVE_INTERVAL_TICKS / speed));
        if (JOBS.size() >= 4) {
            source.sendFailure(Component.literal("[wokcs] 同时最多运行 4 次测试，请等待当前测试结束"));
            return 0;
        }
        JOBS.add(new TestStrike(level, source.getEntity(), point, callId, waves, fall, interval, level.getGameTime()));
        source.sendSuccess(() -> Component.literal("[wokcs] 已排程 " + waves * ClusterBomb.ROUNDS_PER_WAVE
                + " 发；主覆盖 60 格，危险边界 67 格；每 " + interval + " tick 投放一小批"), true);
        return waves * ClusterBomb.ROUNDS_PER_WAVE;
    }

    private static final java.util.List<TestStrike> JOBS = new java.util.ArrayList<>();
    private static final class TestStrike {
        final ServerLevel level; final net.minecraft.world.entity.Entity owner; final Vec3 center; final UUID id;
        final int waves, fall, interval; long due; int wave;
        TestStrike(ServerLevel level, net.minecraft.world.entity.Entity owner, Vec3 center, UUID id, int waves, int fall, int interval, long due) {
            this.level=level; this.owner=owner; this.center=center; this.id=id;
            this.waves=waves; this.fall=fall; this.interval=interval; this.due=due;
        }
    }
    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.LevelTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        var it=JOBS.iterator();
        while (it.hasNext()) {
            TestStrike job=it.next();
            if (job.level!=event.level || job.due>job.level.getGameTime()) continue;
            for (var plan:ClusterFirePlan.wave(job.id,job.center.x,job.center.z,job.wave)) {
                net.minecraft.core.BlockPos pos=net.minecraft.core.BlockPos.containing(plan.x(),job.center.y,plan.z());
                if (!job.level.hasChunkAt(pos) || !job.level.getWorldBorder().isWithinBounds(pos)) continue;
                int ground=job.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ());
                spawn(job.level,plan.x(),ClusterFirePlan.impactY(ground,job.level.getMinBuildHeight(),job.level.getMaxBuildHeight()),plan.z(),job.fall,job.id,job.owner);
            }
            job.due=job.level.getGameTime()+job.interval;
            if (++job.wave>=job.waves) it.remove();
        }
    }
    @SubscribeEvent public static void unload(net.minecraftforge.event.level.LevelEvent.Unload e) { JOBS.removeIf(j->j.level==e.getLevel()); }
    @SubscribeEvent public static void stop(net.minecraftforge.event.server.ServerStoppedEvent e) { JOBS.clear(); }

    /** Spawns one bomblet over the given point. */
    private static int bomblet(CommandContext<CommandSourceStack> context, int fallTicks) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        Vec3 point = Vec3Argument.getVec3(context, "pos");
        boolean ok = spawn(level, point.x, point.y, point.z, fallTicks, UUID.randomUUID(), source.getEntity());
        source.sendSuccess(() -> Component.literal(ok
                ? "[wokcs] 生成 1 发子炸弹，" + fallTicks + " tick 后落地"
                : "[wokcs] 子炸弹生成失败（该位置所在区块未加载？）"), false);
        return ok ? 1 : 0;
    }

    private static boolean spawn(ServerLevel level, double x, double y, double z, int fallTicks,
                                 UUID callId, net.minecraft.world.entity.Entity owner) {
        ClusterBombletEntity bomblet = new ClusterBombletEntity(
                CommanderSupportEntities.CLUSTER_BOMBLET.get(), level);
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(x,y,z))) return false;
        bomblet.aim(x, y, z, fallTicks);
        bomblet.owner(owner);
        if (!level.addFreshEntity(bomblet)) {
            return false;
        }
        ClusterBomblets.remember(callId, bomblet);
        return true;
    }
}
