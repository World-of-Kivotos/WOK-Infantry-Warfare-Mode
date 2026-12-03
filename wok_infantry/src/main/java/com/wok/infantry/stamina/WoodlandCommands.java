package com.wok.infantry.stamina;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class WoodlandCommands {
    private WoodlandCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("woodland").requires(s -> s.hasPermission(2))
                .then(literal("add").then(argument("name", StringArgumentType.string())
                        .then(argument("from", BlockPosArgument.blockPos())
                        .then(argument("to", BlockPosArgument.blockPos()).executes(c -> {
                            var source = c.getSource();
                            String name = StringArgumentType.getString(c, "name");
                            if (name.isBlank()) return fail(source, "区域名称不能为空");
                            var a = BlockPosArgument.getSpawnablePos(c, "from");
                            var b = BlockPosArgument.getSpawnablePos(c, "to");
                            var areas = WoodlandAreas.get(source.getLevel());
                            if (!areas.add(name, a, b)) return fail(source, "当前维度已有同名林地");
                            source.sendSuccess(() -> Component.literal("已添加林地 " + name + " "
                                    + bounds(areas.entries().get(name))), true);
                            return 1;
                        })))))
                .then(literal("remove").then(argument("name", StringArgumentType.string())
                        .suggests((c, builder) -> SharedSuggestionProvider.suggest(
                                WoodlandAreas.get(c.getSource().getLevel()).entries().keySet().stream()
                                        .map(StringArgumentType::escapeIfRequired), builder))
                        .executes(c -> {
                            var source = c.getSource();
                            String name = StringArgumentType.getString(c, "name");
                            if (!WoodlandAreas.get(source.getLevel()).remove(name)) return fail(source, "未找到林地");
                            source.sendSuccess(() -> Component.literal("已移除林地 " + name), true);
                            return 1;
                        })))
                .then(literal("list").executes(c -> {
                    var source = c.getSource();
                    var boxes = WoodlandAreas.get(source.getLevel()).entries();
                    source.sendSuccess(() -> Component.literal(source.getLevel().dimension().location()
                            + " 手动林地共 " + boxes.size() + " 处"), false);
                    boxes.forEach((name, box) -> source.sendSuccess(
                            () -> Component.literal(name + " " + bounds(box)), false));
                    return boxes.size();
                }))
                .then(literal("check").executes(c -> {
                    var source = c.getSource();
                    var pos = net.minecraft.core.BlockPos.containing(source.getPosition());
                    String name = WoodlandAreas.get(source.getLevel()).containing(pos);
                    if (name != null) {
                        source.sendSuccess(() -> Component.literal("手动林地 " + name), false);
                        return 1;
                    }
                    var result = WoodlandAccess.tryScan(source.getLevel(), pos);
                    if (result == null) return fail(source, "本刻已检测，请稍后重试");
                    source.sendSuccess(() -> Component.literal(result.wooded() ? "植被达标，属于林地"
                            : "未达林地条件，树叶 " + result.leaves() + "/80，原木 " + result.logs() + "/12"), false);
                    return result.wooded() ? 1 : 0;
                })));
    }

    private static String bounds(BoundingBox box) {
        return box.minX() + " " + box.minY() + " " + box.minZ() + " 至 "
                + box.maxX() + " " + box.maxY() + " " + box.maxZ();
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
