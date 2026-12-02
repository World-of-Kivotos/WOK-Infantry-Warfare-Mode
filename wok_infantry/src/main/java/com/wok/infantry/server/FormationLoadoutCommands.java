package com.wok.infantry.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.wok.infantry.ammo.FormationSupplyLedger;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.formation.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class FormationLoadoutCommands {
    private FormationLoadoutCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        var budget = Commands.literal("budget").executes(FormationLoadoutCommands::budget)
                .then(Commands.argument("points", IntegerArgumentType.integer(-1, FormationSupplyPolicy.MAX_BUDGET))
                        .executes(ctx -> edit(ctx, f -> f.editSupply().setBudget(IntegerArgumentType.getInteger(ctx, "points")))));
        var entry = id("entry");
        for (boolean byQuantity : List.of(false, true)) {
            entry.then(Commands.literal(byQuantity ? "quantity" : "ammo")
                    .then(Commands.argument("price", IntegerArgumentType.integer(-1, FormationSupplyPolicy.MAX_PRICE))
                            .executes(ctx -> edit(ctx, f -> {
                                String role = word(ctx, "class"), slot = word(ctx, "slot"), item = word(ctx, "entry");
                                if (f.findClass(role).isEmpty() || !LoadoutService.get(ctx.getSource().getServer())
                                        .map(s -> s.hasEntry(role, slot, item)).orElse(false)) {
                                    throw new IllegalArgumentException("编制、兵种或配装条目无效");
                                }
                                f.editSupply().setPrice(FormationSupplyPolicy.key(role, slot, item), byQuantity,
                                        IntegerArgumentType.getInteger(ctx, "price"));
                            }))));
        }
        var price = Commands.literal("price").then(id("class").then(id("slot").then(entry)));
        root.then(admin("supply").then(id("faction").then(id("formation").then(budget).then(price))));
        var squad = id("squad").executes(ctx -> {
            var form = formation(ctx);
            var def = form == null ? null : form.findSquad(word(ctx, "squad")).orElse(null);
            if (def == null) return fail(ctx, "小队不存在");
            var limits = new LinkedHashMap<String,Integer>();
            form.classes().forEach(r -> limits.put(r.classId(), def.classLimit(r.classId(), r.squadLimit())));
            return reply(ctx, "小队可用名额 " + limits);
        }).then(Commands.literal("inherit").executes(ctx ->
                edit(ctx, f -> f.setSquadRoles(word(ctx, "squad"), Map.of(), false))))
                .then(Commands.literal("allow").then(Commands.argument("roles", StringArgumentType.greedyString())
                        .executes(ctx -> edit(ctx, f -> {
                            var def = f.findSquad(word(ctx, "squad"))
                                    .orElseThrow(() -> new IllegalArgumentException("小队不存在"));
                            f.setSquadRoles(def.callsign(), parseRoles(f, def, word(ctx, "roles")), true);
                        }))));
        return root.then(admin("squad").then(id("faction").then(id("formation").then(squad))));
    }

    static Map<String,Integer> parseRoles(FormationDefinition formation, FormationSquadDefinition squad, String text) {
        var limits = new LinkedHashMap<String,Integer>();
        for (String token : text.strip().split("[, ]+")) {
            String[] pair = token.split("=", -1);
            var role = formation.findClass(pair[0]).orElseThrow(() -> new IllegalArgumentException("未知兵种：" + pair[0]));
            if (pair.length > 2) throw new IllegalArgumentException("请使用 兵种=名额 的格式");
            int limit = Math.min(squad.capacity(), role.squadLimit());
            if (pair.length == 2) {
                try { limit = Integer.parseInt(pair[1]); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("名额必须为整数"); }
            }
            if (limits.putIfAbsent(role.classId(), limit) != null) throw new IllegalArgumentException("兵种重复");
        }
        return limits;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(LoadoutService.ADMIN_PERMISSION_LEVEL));
    }

    private static RequiredArgumentBuilder<CommandSourceStack,String> id(String name) {
        return Commands.argument(name, StringArgumentType.string()).suggests((ctx,builder) -> {
            var service = FormationService.get(ctx.getSource().getServer()).orElse(null);
            if (service == null) return builder.buildFuture();
            var data = service.catalog();
            var values = switch (name) {
                case "faction" -> data.factions().stream().map(FactionDefinition::id).toList();
                case "formation" -> data.findFaction(word(ctx,"faction")).stream().flatMap(f -> f.formations().stream())
                        .map(FormationDefinition::id).toList();
                case "squad" -> java.util.Optional.ofNullable(formation(ctx)).stream().flatMap(f -> f.squads().stream())
                        .map(FormationSquadDefinition::callsign).toList();
                case "class" -> java.util.Optional.ofNullable(formation(ctx)).stream().flatMap(f -> f.classes().stream())
                        .map(FormationClassRule::classId).toList();
                default -> LoadoutService.get(ctx.getSource().getServer())
                        .map(s -> s.entrySuggestions(word(ctx,"class"), name.equals("slot") ? null : word(ctx,"slot")))
                        .orElse(List.of());
            };
            return SharedSuggestionProvider.suggest(values.stream()
                    .map(StringArgumentType::escapeIfRequired), builder);
        });
    }

    private static String word(CommandContext<CommandSourceStack> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    private static FormationDefinition formation(CommandContext<CommandSourceStack> ctx) {
        return FormationService.get(ctx.getSource().getServer()).flatMap(service ->
                service.catalog().findFormation(word(ctx, "faction"), word(ctx, "formation"))).orElse(null);
    }

    private static int budget(CommandContext<CommandSourceStack> ctx) {
        var server = ctx.getSource().getServer();
        var f = formation(ctx);
        if (f == null) return fail(ctx, "编制不存在");
        int cap = f.supply().budget();
        if (cap < 0) return reply(ctx, "此编制使用补给设施自身点数，编制额度不限");
        var deployment = DeploymentService.get(server).orElseThrow();
        int remaining = FormationSupplyLedger.get(server).remaining(deployment.sessionId(),
                word(ctx,"faction") + "/" + f.id(), cap);
        return reply(ctx, "本局编制弹药点数 " + remaining + " / " + cap);
    }

    private static int edit(CommandContext<CommandSourceStack> ctx, Consumer<FormationDefinition> edit) {
        var service = FormationService.get(ctx.getSource().getServer()).orElse(null);
        if (service == null) return fail(ctx, "编制服务未启动");
        var result = service.editLogistics(word(ctx,"faction"), word(ctx,"formation"), edit);
        return result.success() ? reply(ctx, result.message()) : fail(ctx, result.message());
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendFailure(Component.literal(message));
        return 0;
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), false);
        return 1;
    }
}
