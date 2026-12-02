package com.wok.infantry.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.wok.infantry.formation.vote.FormationVotePolicy;
import net.minecraft.server.MinecraftServer;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.battle.BattleRules;
import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.battle.SquadCallsign;
import com.wok.infantry.block.VehicleDeploymentBlock;
import com.wok.infantry.config.InfantryServerConfig;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.deployment.DeploymentView;
import com.wok.infantry.formation.FactionDefinition;
import com.wok.infantry.formation.FormationDefinition;
import com.wok.infantry.integration.tacz.TaczAdsSpeedAdapter;
import com.wok.infantry.network.ServerRequestLimiter;
import com.wok.infantry.network.battle.BattleNetwork;
import com.wok.infantry.network.battle.packet.s2c.OpenWeaponTuningPacket;
import com.wok.infantry.network.formation.FormationNetwork;
import com.wok.infantry.network.formation.FormationSeatState;
import com.wok.infantry.registry.InfantryBlocks;
import com.wok.infantry.stamina.StaminaEvents;
import com.wok.infantry.stamina.StaminaRules;
import com.wok.infantry.stamina.StaminaState;
import com.wok.infantry.support.SupportService;
import com.wok.infantry.testmode.TestModeService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.AngleArgument;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;

/** Minimal command surface for server setup and for exercising the authoritative squad API. */
public final class BattleCommands {
    private BattleCommands() {
    }

    private static LiteralArgumentBuilder<CommandSourceStack> deploymentBeaconCommand() {
        return Commands.literal("beacon")
                .requires(source -> source.hasPermission(BattleRules.ADMIN_PERMISSION_LEVEL))
                .then(Commands.literal("place")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (Faction faction : Faction.values()) {
                                        builder.suggest(faction.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("dimension",
                                                DimensionArgument.dimension())
                                        .then(Commands.argument("position",
                                                        BlockPosArgument.blockPos())
                                                .executes(context -> placeDeploymentBeacon(
                                                        context.getSource(),
                                                        StringArgumentType.getString(
                                                                context, "faction"),
                                                        DimensionArgument.getDimension(
                                                                context, "dimension"),
                                                        BlockPosArgument.getBlockPos(
                                                                context, "position"),
                                                        context.getSource().getRotation().y))
                                                .then(Commands.argument("yaw",
                                                                AngleArgument.angle())
                                                        .executes(context ->
                                                                placeDeploymentBeacon(
                                                                        context.getSource(),
                                                                        StringArgumentType.getString(
                                                                                context, "faction"),
                                                                        DimensionArgument.getDimension(
                                                                                context, "dimension"),
                                                                        BlockPosArgument.getBlockPos(
                                                                                context, "position"),
                                                                        AngleArgument.getAngle(
                                                                                context, "yaw"))))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                .then(Commands.argument("position", BlockPosArgument.blockPos())
                                        .executes(context -> removeDeploymentBeacon(
                                                context.getSource(),
                                                DimensionArgument.getDimension(
                                                        context, "dimension"),
                                                BlockPosArgument.getBlockPos(
                                                        context, "position"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> vehicleDeploymentCommand() {
        return Commands.literal("vehicle")
                .requires(source -> source.hasPermission(BattleRules.ADMIN_PERMISSION_LEVEL))
                .then(Commands.literal("place")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (Faction faction : Faction.values()) {
                                        builder.suggest(faction.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("dimension",
                                                DimensionArgument.dimension())
                                        .then(Commands.argument("position",
                                                        BlockPosArgument.blockPos())
                                                .executes(context -> placeVehicleDeployment(
                                                        context.getSource(),
                                                        StringArgumentType.getString(
                                                                context, "faction"),
                                                        DimensionArgument.getDimension(
                                                                context, "dimension"),
                                                        BlockPosArgument.getBlockPos(
                                                                context, "position"),
                                                        context.getSource().getRotation().y))
                                                .then(Commands.argument("yaw",
                                                                AngleArgument.angle())
                                                        .executes(context ->
                                                                placeVehicleDeployment(
                                                                        context.getSource(),
                                                                        StringArgumentType.getString(
                                                                                context, "faction"),
                                                                        DimensionArgument.getDimension(
                                                                                context, "dimension"),
                                                                        BlockPosArgument.getBlockPos(
                                                                                context, "position"),
                                                                        AngleArgument.getAngle(
                                                                                context, "yaw"))))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                .then(Commands.argument("position", BlockPosArgument.blockPos())
                                        .executes(context -> removeVehicleDeployment(
                                                context.getSource(),
                                                DimensionArgument.getDimension(
                                                        context, "dimension"),
                                                BlockPosArgument.getBlockPos(
                                                        context, "position"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> formationCommand() {
        return Commands.literal("formation")
                .then(Commands.literal("catalog")
                        .executes(context -> formationCatalog(context.getSource())))
                .then(Commands.literal("join")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .executes(context -> selectFaction(
                                        context.getSource(), StringArgumentType.getString(
                                                context, "faction")))))
                .then(Commands.literal("vote")
                        .then(Commands.argument("formation", StringArgumentType.word())
                                .executes(context -> castFormationVote(
                                        context.getSource(), StringArgumentType.getString(
                                                context, "formation")))))
                .then(Commands.literal("select")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    FormationService.get(context.getSource().getServer())
                                            .ifPresent(service -> service.catalog().factions()
                                                    .forEach(faction -> builder.suggest(faction.id())));
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("formation", StringArgumentType.word())
                                        .executes(context -> selectFormation(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "faction"),
                                                StringArgumentType.getString(
                                                        context, "formation"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> ammoSupplyCommand() {
        return Commands.literal("ammo")
                .then(Commands.literal("status")
                        .executes(context -> ammoSupplyStatus(context.getSource())))
                .then(Commands.literal("limit")
                        .requires(source -> source.hasPermission(
                                BattleRules.ADMIN_PERMISSION_LEVEL))
                        .then(Commands.argument("rounds", IntegerArgumentType.integer(
                                        InfantryServerConfig.MIN_AMMO_RESERVE_LIMIT,
                                        InfantryServerConfig.MAX_AMMO_RESERVE_LIMIT))
                                .executes(context -> setAmmoSupplyLimit(
                                        context.getSource(),
                                        IntegerArgumentType.getInteger(context, "rounds")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> formationAdminCommand() {
        return CatalogTransferCommands.attach(Commands.literal("formation"))
                .then(Commands.literal("reload")
                        .executes(context -> reloadFormations(context.getSource())))
                .then(Commands.literal("assign")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("formation",
                                                        StringArgumentType.word())
                                                .executes(context -> assignFormation(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(
                                                                context, "player"),
                                                        StringArgumentType.getString(
                                                                context, "faction"),
                                                        StringArgumentType.getString(
                                                                context, "formation")))))))
                .then(Commands.literal("vote")
                        .then(Commands.literal("open")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("allowVoteChange", BoolArgumentType.bool())
                                                .executes(context -> openFormationVote(context.getSource(),
                                                        StringArgumentType.getString(context, "faction"),
                                                        BoolArgumentType.getBool(context, "allowVoteChange"),
                                                        FormationVotePolicy.DEFAULT_DURATION_SECONDS))
                                                .then(Commands.argument("seconds", IntegerArgumentType.integer(
                                                                1, FormationVotePolicy.MAX_DURATION_SECONDS))
                                                        .executes(context -> openFormationVote(context.getSource(),
                                                                StringArgumentType.getString(context, "faction"),
                                                                BoolArgumentType.getBool(context, "allowVoteChange"),
                                                                IntegerArgumentType.getInteger(context, "seconds")))))))
                        .then(Commands.literal("end")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .executes(context -> endFormationVote(context.getSource(),
                                                StringArgumentType.getString(context, "faction")))))
                        .then(Commands.literal("lock")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("formation", StringArgumentType.word())
                                                .executes(context -> endFormationVote(context.getSource(),
                                                        StringArgumentType.getString(context, "faction")))))))
                .then(Commands.literal("vehicles")
                        .then(Commands.literal("deploy")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("formation",
                                                        StringArgumentType.word())
                                                .executes(context -> deployFormationVehicles(
                                                        context.getSource(),
                                                        StringArgumentType.getString(
                                                                context, "faction"),
                                                        StringArgumentType.getString(
                                                                context, "formation"))))))
                        .then(Commands.literal("reset")
                                .executes(context -> resetFormationVehicles(
                                        context.getSource())))
                        .then(Commands.literal("activate")
                                .executes(context -> activateFormationVehicles(
                                        context.getSource()))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> supportAdminCommand() {
        return Commands.literal("support")
                .then(Commands.literal("cooldown")
                        .then(Commands.literal("clear")
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (Faction faction : Faction.values()) {
                                                builder.suggest(faction.id());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("supportId",
                                                        ResourceLocationArgument.id())
                                                .suggests((context, builder) -> {
                                                    SupportService.get(context.getSource()
                                                                    .getServer())
                                                            .ifPresent(service -> service
                                                                    .registeredSupportIds()
                                                                    .forEach(id -> builder.suggest(
                                                                            id.toString())));
                                                    return builder.buildFuture();
                                                })
                                                .executes(context -> clearSupportCooldown(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context,
                                                                "faction"),
                                                        ResourceLocationArgument.getId(context,
                                                                "supportId")))))));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("battle")
                .then(Commands.literal("status")
                        .executes(context -> status(context.getSource())))
                .then(ammoSupplyCommand())
                .then(formationCommand())
                .then(Commands.literal("squad")
                        .then(Commands.literal("create")
                                .then(Commands.argument("callsign", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (SquadCallsign callsign : SquadCallsign.values()) {
                                                builder.suggest(callsign.id());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> squadAction(context.getSource(),
                                                callsign(context, "callsign"), BattleService::createSquad))))
                        .then(Commands.literal("join")
                                .then(Commands.argument("callsign", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (SquadCallsign callsign : SquadCallsign.values()) {
                                                builder.suggest(callsign.id());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> squadAction(context.getSource(),
                                                callsign(context, "callsign"), BattleService::joinSquad))))
                        .then(Commands.literal("leave")
                                .executes(context -> playerAction(context.getSource(),
                                        BattleService::leaveSquad)))
                        .then(Commands.literal("disband")
                                .executes(context -> playerAction(context.getSource(),
                                        BattleService::disbandSquad)))
                        .then(Commands.literal("transfer")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> targetAction(context.getSource(),
                                                EntityArgument.getPlayer(context, "player").getUUID(),
                                                BattleService::transferLeadership))))
                        .then(Commands.literal("kick")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> targetAction(context.getSource(),
                                                EntityArgument.getPlayer(context, "player").getUUID(),
                                                BattleService::kickMember)))))
                .then(Commands.literal("commander")
                        .then(Commands.literal("claim")
                                .executes(context -> playerAction(context.getSource(),
                                        BattleService::claimCommander)))
                        .then(Commands.literal("resign")
                                .executes(context -> playerAction(context.getSource(),
                                        BattleService::resignCommander)))
                        .then(Commands.literal("transfer")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> targetAction(context.getSource(),
                                                EntityArgument.getPlayer(context, "player").getUUID(),
                                                BattleService::transferCommander)))))
                .then(Commands.literal("deployment")
                        .then(Commands.literal("status")
                                .executes(context -> deploymentStatus(context.getSource())))
                        .then(Commands.literal("select")
                                .then(Commands.argument("point", StringArgumentType.word())
                                        .executes(context -> selectDeploymentPoint(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "point")))))
                        .then(Commands.literal("deploy")
                                .executes(context -> deploymentAction(context.getSource(),
                                        DeploymentService::deploy)))
                        .then(Commands.literal("redeploy")
                                .executes(context -> deploymentAction(context.getSource(),
                                        DeploymentService::redeploy)))
                        .then(Commands.literal("resupply")
                                .executes(context -> deploymentAction(context.getSource(),
                                        DeploymentService::resupply)))
                        .then(Commands.literal("setbase")
                                .requires(source -> source.hasPermission(
                                        BattleRules.ADMIN_PERMISSION_LEVEL))
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (Faction faction : Faction.values()) {
                                                builder.suggest(faction.id());
                                            }
                                            return builder.buildFuture();
                                         })
                                         .executes(context -> setDeploymentBase(
                                                 context.getSource(),
                                                 StringArgumentType.getString(context, "faction")))
                                         .then(Commands.argument("dimension",
                                                         DimensionArgument.dimension())
                                                 .then(Commands.argument("position",
                                                                 BlockPosArgument.blockPos())
                                                         .executes(context -> setDeploymentBaseAt(
                                                                 context.getSource(),
                                                                 StringArgumentType.getString(
                                                                         context, "faction"),
                                                                 DimensionArgument.getDimension(
                                                                         context, "dimension"),
                                                                 BlockPosArgument.getBlockPos(
                                                                         context, "position"),
                                                                 context.getSource().getRotation().y))
                                                         .then(Commands.argument("yaw",
                                                                         AngleArgument.angle())
                                                                 .executes(context ->
                                                                         setDeploymentBaseAt(
                                                                                 context.getSource(),
                                                                                 StringArgumentType.getString(
                                                                                         context, "faction"),
                                                                                 DimensionArgument.getDimension(
                                                                                         context, "dimension"),
                                                                                 BlockPosArgument.getBlockPos(
                                                                                         context, "position"),
                                                                                 AngleArgument.getAngle(
                                                                                         context, "yaw"))))))))
                        .then(deploymentBeaconCommand())
                        .then(vehicleDeploymentCommand())
                        .then(Commands.literal("clearbase")
                                .requires(source -> source.hasPermission(
                                        BattleRules.ADMIN_PERMISSION_LEVEL))
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            for (Faction faction : Faction.values()) {
                                                builder.suggest(faction.id());
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> clearDeploymentBase(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "faction"))))))
                .then(Commands.literal("admin")
                        .requires(source -> source.hasPermission(BattleRules.ADMIN_PERMISSION_LEVEL))
                        .then(formationAdminCommand())
                        .then(supportAdminCommand())
                        .then(testCommand())
                        .then(heldWeaponCommand())
                        .then(staminaAdminCommand())
                        .then(Commands.literal("assign")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("faction", StringArgumentType.word())
                                                .suggests((context, builder) -> {
                                                    for (Faction faction : Faction.values()) {
                                                        builder.suggest(faction.id());
                                                    }
                                                    return builder.buildFuture();
                                                })
                                                .executes(context -> assignFaction(
                                                        context.getSource(),
                                                        EntityArgument.getPlayer(context, "player"),
                                                        StringArgumentType.getString(context, "faction"))))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> targetAction(context.getSource(),
                                                EntityArgument.getPlayer(context, "player").getUUID(),
                                                BattleService::removeFromBattle))))
                        .then(Commands.literal("reset")
                                .executes(context -> resetBattle(context.getSource())))));
    }

    private static int clearSupportCooldown(CommandSourceStack source, String factionId,
                                            ResourceLocation supportId) {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        SupportService service = SupportService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("支援服务尚未启动"));
            return 0;
        }
        boolean changed = service.clearCooldown(faction, supportId);
        String message = changed
                ? "已清除 " + faction.id() + " 阵营的支援冷却: " + supportId
                : faction.id() + " 阵营的该支援已经可以使用: " + supportId;
        source.sendSuccess(() -> Component.literal(message
                + "（正在执行的支援任务不会被中断）"), true);
        return 1;
    }

    /**
     * {@code /battle admin test ...} (the parent {@code admin} node requires permission two):
     * the per-player vehicle test mode, the server-wide test mode switch and the one-click test
     * start of 0.4.0-beta.2.
     */
    static LiteralArgumentBuilder<CommandSourceStack> testCommand() {
        return Commands.literal("test")
                .then(Commands.literal("mode")
                        .then(Commands.literal("on")
                                .executes(context -> setTestMode(context.getSource(), true)))
                        .then(Commands.literal("off")
                                .executes(context -> setTestMode(context.getSource(), false)))
                        .then(Commands.literal("status")
                                .executes(context -> testModeStatus(context.getSource()))))
                .then(Commands.literal("start")
                        .executes(context -> testStart(context.getSource(), null, null, null))
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    FormationService.get(context.getSource().getServer())
                                            .ifPresent(service -> service.catalog().factions()
                                                    .forEach(faction -> builder.suggest(faction.id())));
                                    return builder.buildFuture();
                                })
                                .executes(context -> testStart(context.getSource(),
                                        StringArgumentType.getString(context, "faction"), null,
                                        null))
                                .then(Commands.argument("formation", StringArgumentType.word())
                                        .suggests((context, builder) -> {
                                            String factionId = StringArgumentType.getString(
                                                    context, "faction");
                                            FormationService.get(context.getSource().getServer())
                                                    .flatMap(service -> service.catalog()
                                                            .findFaction(factionId))
                                                    .ifPresent(faction -> faction.formations()
                                                            .forEach(formation -> builder.suggest(
                                                                    formation.id())));
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> testStart(context.getSource(),
                                                StringArgumentType.getString(context, "faction"),
                                                StringArgumentType.getString(context, "formation"),
                                                null))
                                        .then(Commands.argument("player",
                                                        EntityArgument.player())
                                                .executes(context -> testStart(
                                                        context.getSource(),
                                                        StringArgumentType.getString(
                                                                context, "faction"),
                                                        StringArgumentType.getString(
                                                                context, "formation"),
                                                        EntityArgument.getPlayer(
                                                                context, "player")))))))
                .then(Commands.literal("vehicle")
                        .then(Commands.literal("on")
                                .executes(context -> setVehicleTestMode(
                                        context.getSource(),
                                        context.getSource().getPlayerOrException(), true))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> setVehicleTestMode(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                true))))
                        .then(Commands.literal("off")
                                .executes(context -> setVehicleTestMode(
                                        context.getSource(),
                                        context.getSource().getPlayerOrException(), false))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> setVehicleTestMode(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"),
                                                false))))
                        .then(Commands.literal("status")
                                .executes(context -> vehicleTestStatus(
                                        context.getSource(),
                                        context.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> vehicleTestStatus(
                                                context.getSource(),
                                                EntityArgument.getPlayer(context, "player"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> heldWeaponCommand() {
        return Commands.literal("weapon")
                .then(Commands.literal("edit")
                        .executes(context -> openHeldWeaponEditor(
                                context.getSource())))
                .then(Commands.literal("ads")
                        .then(Commands.literal("reset")
                                .executes(context -> resetHeldWeaponAds(
                                        context.getSource())))
                        .then(Commands.argument("slowdownPercent", IntegerArgumentType.integer(
                                        AdsSpeedPolicyBounds.MIN_PERCENT,
                                        AdsSpeedPolicyBounds.MAX_PERCENT))
                                .executes(context -> setHeldWeaponAds(
                                        context.getSource(), IntegerArgumentType.getInteger(
                                                context, "slowdownPercent")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> staminaAdminCommand() {
        return Commands.literal("stamina")
                .then(Commands.literal("status")
                        .executes(context -> staminaStatus(context.getSource())))
                .then(Commands.literal("reset")
                        .executes(context -> setStamina(context.getSource(),
                                StaminaRules.MAX_STAMINA, StaminaRules.MAX_STAMINA)))
                .then(Commands.literal("set")
                        .then(Commands.argument("arms", IntegerArgumentType.integer(
                                        0, (int) StaminaRules.MAX_STAMINA))
                                .then(Commands.argument("legs", IntegerArgumentType.integer(
                                                0, (int) StaminaRules.MAX_STAMINA))
                                        .executes(context -> setStamina(
                                                context.getSource(),
                                                IntegerArgumentType.getInteger(
                                                        context, "arms"),
                                                IntegerArgumentType.getInteger(
                                                        context, "legs"))))));
    }

    private static int staminaStatus(CommandSourceStack source)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        StaminaState state = StaminaState.load(player);
        source.sendSuccess(() -> Component.translatable(
                "message.wok_infantry.stamina.admin.status",
                Math.round(state.arms()), Math.round(state.legs())), false);
        return 1;
    }

    private static int setStamina(CommandSourceStack source, float arms, float legs)
            throws CommandSyntaxException {
        StaminaState state = StaminaEvents.overwrite(
                source.getPlayerOrException(), arms, legs);
        source.sendSuccess(() -> Component.translatable(
                "message.wok_infantry.stamina.admin.set",
                Math.round(state.arms()), Math.round(state.legs())), false);
        return 1;
    }

    public static int openHeldWeaponEditor(CommandSourceStack source)
            throws CommandSyntaxException {
        if (!source.hasPermission(BattleRules.ADMIN_PERMISSION_LEVEL)) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_tuning.permission"));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (!TaczAdsSpeedAdapter.available()) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.tacz_unavailable"));
            return 0;
        }
        if (!TaczAdsSpeedAdapter.isGun(stack)) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.not_gun"));
            return 0;
        }
        UUID editorId = TaczAdsSpeedAdapter.ensureEditorId(stack);
        if (editorId == null || !BattleNetwork.isInitialized()) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_tuning.unavailable"));
            return 0;
        }
        syncHeldStack(player);
        BattleNetwork.sendToPlayer(player, new OpenWeaponTuningPacket(editorId,
                stack.getHoverName(), TaczAdsSpeedAdapter.tuning(stack)));
        return 1;
    }

    private static int setHeldWeaponAds(CommandSourceStack source, int slowdownPercent)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (!TaczAdsSpeedAdapter.available()) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.tacz_unavailable"));
            return 0;
        }
        if (!TaczAdsSpeedAdapter.setSlowdown(stack, slowdownPercent)) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.not_gun"));
            return 0;
        }
        syncHeldStack(player);
        TaczAdsSpeedAdapter.refresh(player, stack);
        float durationMultiplier = 1.0F / TaczAdsSpeedAdapter.speedScale(stack);
        source.sendSuccess(() -> Component.translatable(
                "message.wok_infantry.weapon_ads.applied", stack.getHoverName(),
                slowdownPercent, String.format(Locale.ROOT, "%.2f", durationMultiplier)), false);
        return 1;
    }

    private static int resetHeldWeaponAds(CommandSourceStack source)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        if (!TaczAdsSpeedAdapter.available()) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.tacz_unavailable"));
            return 0;
        }
        if (!TaczAdsSpeedAdapter.isGun(stack)) {
            source.sendFailure(Component.translatable(
                    "message.wok_infantry.weapon_ads.not_gun"));
            return 0;
        }
        TaczAdsSpeedAdapter.clearSlowdown(stack);
        syncHeldStack(player);
        TaczAdsSpeedAdapter.refresh(player, stack);
        source.sendSuccess(() -> Component.translatable(
                "message.wok_infantry.weapon_ads.reset", stack.getHoverName()), false);
        return 1;
    }

    private static void syncHeldStack(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
    }

    private static final class AdsSpeedPolicyBounds {
        private static final int MIN_PERCENT = 0;
        private static final int MAX_PERCENT = 90;

        private AdsSpeedPolicyBounds() {
        }
    }

    private static int status(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withService(source, service -> {
            String faction = service.factionOf(player.getUUID())
                    .map(Faction::id).orElse("unassigned");
            String formation = service.formationOf(player.getUUID()).orElse("unassigned");
            String squad = service.squadOf(player.getUUID())
                    .map(SquadCallsign::id).orElse("none");
            source.sendSuccess(() -> Component.literal(
                    "battleSide=" + faction + ", formation=" + formation + ", squad=" + squad
                            + ", class=" + service.assignedClass(player.getUUID())), false);
            return 1;
        });
    }

    private static int ammoSupplyStatus(CommandSourceStack source) {
        int limit = InfantryServerConfig.ammoReserveLimit();
        int cooldownSeconds = InfantryServerConfig.ammoSupplyCooldownTicks() / 20;
        source.sendSuccess(() -> Component.literal("小型箱 100 点，大型站 1500 点；"
                + "中间威力弹 1 点/发，全威力弹 3 点/发，爆炸物 50 点/发；"
                + "每种备用弹上限 " + limit + " 发；成功补给冷却 "
                + cooldownSeconds + " 秒"), false);
        return limit;
    }

    private static int setAmmoSupplyLimit(CommandSourceStack source, int rounds) {
        if (!InfantryServerConfig.setAmmoReserveLimit(rounds)) {
            source.sendFailure(Component.literal("服务端配置尚未载入，弹药上限未修改"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("弹药补给上限已设为每种 " + rounds
                + " 发（不会删除玩家当前超出的弹药）"), true);
        return rounds;
    }

    private static int formationCatalog(CommandSourceStack source) {
        FormationService service = FormationService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        String summary = service.catalog().factions().stream()
                .map(faction -> faction.id() + "=[" + faction.formations().stream()
                        .map(FormationDefinition::id)
                        .collect(java.util.stream.Collectors.joining(",")) + "]")
                .collect(java.util.stream.Collectors.joining("; "));
        source.sendSuccess(() -> Component.literal("generation=" + service.generation()
                + ", factions=" + summary), false);
        return 1;
    }

    private static int selectFormation(CommandSourceStack source, String factionId,
                                       String formationId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!ServerRequestLimiter.allow(player,
                ServerRequestLimiter.Kind.FORMATION_SELECTION)) {
            source.sendFailure(Component.literal("阵营编制选择操作过于频繁，请稍后重试"));
            return 0;
        }
        FormationService service = FormationService.get(player).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        FormationSeatState before = FormationSeatState.of(player);
        ActionResult result = service.select(player, service.generation(), factionId,
                formationId);
        if (FormationNetwork.isInitialized()) {
            FormationNetwork.finishSelection(player, result, before);
        }
        return sendResult(source, result);
    }

    private static int selectFaction(CommandSourceStack source, String factionId)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!ServerRequestLimiter.allow(player,
                ServerRequestLimiter.Kind.FORMATION_SELECTION)) {
            source.sendFailure(Component.literal("阵营选择操作过于频繁，请稍后重试"));
            return 0;
        }
        FormationService service = FormationService.get(player).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        FormationSeatState before = FormationSeatState.of(player);
        ActionResult result = service.selectFaction(player, service.generation(), factionId);
        if (FormationNetwork.isInitialized()) {
            FormationNetwork.finishFactionSelection(player, result, before);
        }
        return sendResult(source, result);
    }

    private static int castFormationVote(CommandSourceStack source, String formationId)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!ServerRequestLimiter.allow(player,
                ServerRequestLimiter.Kind.FORMATION_SELECTION)) {
            source.sendFailure(Component.literal("编制投票操作过于频繁，请稍后重试"));
            return 0;
        }
        FormationService service = FormationService.get(player).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        FormationSeatState before = FormationSeatState.of(player);
        ActionResult result = service.castVote(player, service.generation(), formationId);
        if (FormationNetwork.isInitialized()) {
            FormationNetwork.finishVote(player, result, before);
        }
        return sendResult(source, result);
    }

    private static int reloadFormations(CommandSourceStack source) {
        FormationService service = FormationService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        long previousGeneration = service.generation();
        ActionResult result = service.reload();
        boolean applied = service.generation() != previousGeneration;
        if (applied && FormationNetwork.isInitialized()) {
            FormationNetwork.forEachRecipient(
                    List.copyOf(source.getServer().getPlayerList().getPlayers()), player -> {
                        boolean required = service.snapshotFor(player).selectionRequired();
                        if (required && BattleNetwork.isInitialized()) {
                            BattleNetwork.sendClearToPlayer(player);
                        }
                        FormationNetwork.sendSnapshotToPlayer(player, required);
                    });
        }
        return sendResult(source, result);
    }

    private static int assignFormation(CommandSourceStack source, ServerPlayer target,
                                       String factionId, String formationId)
            throws CommandSyntaxException {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        ServerPlayer administrator = source.getPlayerOrException();
        FormationSeatState before = FormationSeatState.of(target);
        // vote-02: after the lock only the locked formation, before it only the faction.
        ActionResult result = formations.adminAssign(administrator, target, factionId,
                formationId);
        finishAssignment(source, target, result, before);
        return sendResult(source, result);
    }

    /**
     * Administrator assignment answered: the administrator's vote page footer shows the receipt
     * like the vote commands do; the target and both factions' members are updated only when
     * the target's faction or formation really changed.
     */
    private static void finishAssignment(CommandSourceStack source, ServerPlayer target,
                                         ActionResult result, FormationSeatState before) {
        sendFormationReceipt(source, result);
        if (result.success() && FormationNetwork.isInitialized()) {
            FormationNetwork.finishAdminAssignment(target, before);
        }
    }

    private static int openFormationVote(CommandSourceStack source, String factionId,
                                         boolean allowVoteChange, int seconds)
            throws CommandSyntaxException {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        ActionResult result = formations.openVote(source, factionId, allowVoteChange, seconds);
        sendFormationReceipt(source, result);
        if (result.success()) {
            broadcastVoteOpened(source, formations,
                    formations.battleSideForPublicFaction(factionId).orElse(null));
        }
        return sendResult(source, result);
    }

    private static int endFormationVote(CommandSourceStack source, String factionId) {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        ActionResult result = formations.endVote(source, factionId);
        sendFormationReceipt(source, result);
        return sendResult(source, result);
    }

    /** Administrator vote commands also answer in the vote page footer, not only in chat. */
    private static void sendFormationReceipt(CommandSourceStack source, ActionResult result) {
        if (FormationNetwork.isInitialized() && source.getEntity() instanceof ServerPlayer player) {
            FormationNetwork.sendResult(player, result);
        }
    }

    /**
     * A ballot opened: members of that faction and players without a faction see the vote page;
     * everyone else only refreshes the faction's phase.
     */
    private static void broadcastVoteOpened(CommandSourceStack source,
                                            FormationService formations, Faction side) {
        if (!FormationNetwork.isInitialized()) {
            return;
        }
        FormationNetwork.forEachRecipient(
                List.copyOf(source.getServer().getPlayerList().getPlayers()), player -> {
                    Faction playerSide = BattleService.get(player)
                            .flatMap(battle -> battle.factionOf(player.getUUID())).orElse(null);
                    FormationNetwork.sendSnapshotToPlayer(player, playerSide == null
                            || playerSide == side);
                });
    }

    /**
     * A ballot locked: only the locked faction receives the formation (battle snapshot first,
     * then the catalog with the lock notice, so its clients open the deployment page or show the
     * HUD notice); everyone else, including the other faction, only refreshes the catalog.
     */
    static void broadcastVoteFinished(MinecraftServer server, FormationService formations,
                                      Faction side, String message) {
        if (!FormationNetwork.isInitialized()) {
            return;
        }
        FormationNetwork.forEachRecipient(
                List.copyOf(server.getPlayerList().getPlayers()), player -> {
                    Faction playerSide = BattleService.get(player)
                            .flatMap(battle -> battle.factionOf(player.getUUID())).orElse(null);
                    if (playerSide == side) player.sendSystemMessage(Component.literal(message));
                    if (side != null && playerSide == side
                            && formations.selectedFormation(player.getUUID()).isPresent()) {
                        FormationNetwork.sendFormationApplied(player);
                    } else {
                        FormationNetwork.sendSnapshotToPlayer(player, false);
                    }
                });
    }

    private static int assignFaction(CommandSourceStack source, ServerPlayer target,
                                     String factionId)
            throws CommandSyntaxException {
        Faction battleSide = Faction.byId(factionId).orElse(null);
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (battleSide == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        // vote-03: the side's public faction under the vote rules, no hard-coded "default".
        ServerPlayer administrator = source.getPlayerOrException();
        FormationSeatState before = FormationSeatState.of(target);
        ActionResult result = formations.adminAssignBattleSide(administrator, target,
                battleSide);
        finishAssignment(source, target, result, before);
        return sendResult(source, result);
    }

    private static int deployFormationVehicles(CommandSourceStack source, String factionId,
                                                String formationId) {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        return sendResult(source,
                formations.deployVehicles(factionId, formationId).result());
    }

    private static int resetFormationVehicles(CommandSourceStack source) {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        if (formations == null) {
            source.sendFailure(Component.literal("阵营编制服务尚未启动"));
            return 0;
        }
        return sendResult(source, formations.resetActiveVehicleSession());
    }

    private static int activateFormationVehicles(CommandSourceStack source) {
        FormationService formations = FormationService.get(source.getServer()).orElse(null);
        DeploymentService deployment = DeploymentService.get(source.getServer()).orElse(null);
        if (formations == null || deployment == null) {
            source.sendFailure(Component.literal("阵营编制或部署服务尚未启动"));
            return 0;
        }
        return sendResult(source, formations.activateVehicleSession(deployment.sessionId()));
    }

    private static int setVehicleTestMode(CommandSourceStack source, ServerPlayer target,
                                          boolean enabled) {
        return withDeploymentService(source, service -> sendResult(source,
                service.setVehicleTestMode(source, target, enabled)));
    }

    private static int setTestMode(CommandSourceStack source, boolean enabled) {
        TestModeService service = TestModeService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("测试模式服务尚未启动"));
            return 0;
        }
        String actor = source.getEntity() instanceof ServerPlayer player
                ? player.getGameProfile().getName() : TestModeService.CONSOLE_NAME;
        TestModeService.Report report = service.setEnabled(enabled, actor);
        // The switch itself is announced to every player; the lines go to the administrator.
        report.lines().forEach(line -> source.sendSuccess(() -> Component.literal(line), false));
        return 1;
    }

    private static int testModeStatus(CommandSourceStack source) {
        TestModeService service = TestModeService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("测试模式服务尚未启动"));
            return 0;
        }
        service.status().forEach(line -> source.sendSuccess(() -> Component.literal(line), false));
        return 1;
    }

    /**
     * {@code /battle admin test start [faction] [formation] [player]}: an in-game administrator
     * only (the vote and assignment steps run as that administrator); the player argument puts
     * a second player (LAN test) through the same steps.
     */
    private static int testStart(CommandSourceStack source, String factionId, String formationId,
                                 ServerPlayer target) throws CommandSyntaxException {
        ServerPlayer administrator = source.getPlayerOrException();
        TestModeService service = TestModeService.get(source.getServer()).orElse(null);
        if (service == null) {
            source.sendFailure(Component.literal("测试模式服务尚未启动"));
            return 0;
        }
        TestModeService.Report report = service.testStart(administrator, target, factionId,
                formationId);
        List<String> lines = report.lines();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (index == report.failureLine()) {
                source.sendFailure(Component.literal("[" + report.result().code().name() + "] "
                        + line));
            } else {
                source.sendSuccess(() -> Component.literal(line), false);
            }
        }
        return report.success() ? 1 : 0;
    }

    private static int vehicleTestStatus(CommandSourceStack source, ServerPlayer target) {
        return withDeploymentService(source, service -> {
            boolean enabled = service.isVehicleTestMode(target.getUUID());
            source.sendSuccess(() -> Component.literal(target.getGameProfile().getName()
                    + " 的载具测试模式：" + (enabled ? "已开启" : "已关闭")), false);
            return 1;
        });
    }

    private static int resetBattle(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer administrator = source.getPlayerOrException();
        return withService(source, service -> {
            ActionResult result = service.resetBattle(administrator);
            int response = sendResult(source, result);
            if (result.success() && FormationNetwork.isInitialized()) {
                FormationNetwork.forEachRecipient(
                        List.copyOf(source.getServer().getPlayerList().getPlayers()), player -> {
                            if (BattleNetwork.isInitialized()) {
                                BattleNetwork.sendClearToPlayer(player);
                            }
                            FormationNetwork.sendSnapshotToPlayer(player, true);
                        });
            }
            return response;
        });
    }

    private static int deploymentStatus(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withDeploymentService(source, service -> {
            DeploymentView view = service.viewFor(player);
            String point = view.selectedPointId() == null ? "none"
                    : view.selectedPointId().toString();
            String available = view.points().stream()
                    .map(candidate -> candidate.id() + "@" + candidate.dimension()
                            + ":" + candidate.position().toShortString())
                    .collect(java.util.stream.Collectors.joining(","));
            source.sendSuccess(() -> Component.literal("phase=" + view.phase().name().toLowerCase()
                    + ", waitTicks=" + view.waitingTicks()
                    + ", resupplyTicks=" + view.resupplyTicks()
                    + ", selected=" + point
                    + ", available=" + (available.isEmpty() ? "none" : available)), false);
            return 1;
        });
    }

    private static int selectDeploymentPoint(CommandSourceStack source, String encodedId)
            throws CommandSyntaxException {
        UUID pointId;
        try {
            pointId = UUID.fromString(encodedId);
        } catch (IllegalArgumentException exception) {
            source.sendFailure(Component.literal("无效部署点 UUID"));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        return withDeploymentService(source, service -> sendResult(source,
                service.selectPoint(player, pointId)));
    }

    private static int deploymentAction(CommandSourceStack source,
                                        DeploymentOperation operation)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withDeploymentService(source, service -> sendResult(source,
                operation.apply(service, player)));
    }

    private static int clearDeploymentBase(CommandSourceStack source, String factionId) {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        return withDeploymentService(source, service -> sendResult(source,
                service.clearMainBase(source, faction)));
    }

    private static int setDeploymentBase(CommandSourceStack source, String factionId)
            throws CommandSyntaxException {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        return withDeploymentService(source, service -> sendResult(source,
                service.setMainBaseAt(player, faction, source.getLevel(),
                        net.minecraft.core.BlockPos.containing(source.getPosition()),
                        source.getRotation().y)));
    }

    private static int setDeploymentBaseAt(CommandSourceStack source, String factionId,
                                           ServerLevel level, BlockPos position, float yaw) {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        return withDeploymentService(source, service -> sendResult(source,
                service.setMainBaseAt(source, faction, level, position, yaw)));
    }

    private static int placeDeploymentBeacon(CommandSourceStack source, String factionId,
                                             ServerLevel level, BlockPos position, float yaw) {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        return withDeploymentService(source, service -> {
            BlockState previous = level.getBlockState(position);
            boolean existingBeacon = previous.is(InfantryBlocks.DEPLOYMENT_BEACON.get());
            if (!existingBeacon && !previous.isAir()) {
                source.sendFailure(Component.literal("目标坐标必须为空气或已有部署信标"));
                return 0;
            }
            if (!existingBeacon && !level.setBlock(position,
                    InfantryBlocks.DEPLOYMENT_BEACON.get().defaultBlockState(),
                    Block.UPDATE_ALL)) {
                source.sendFailure(Component.literal("无法在目标坐标放置部署信标"));
                return 0;
            }
            ActionResult result = service.bindBeacon(source, faction, level, position, yaw);
            if (!result.success() && !existingBeacon
                    && !level.setBlock(position, previous, Block.UPDATE_ALL)) {
                com.wok.infantry.WokInfantryMod.LOGGER.error(
                        "Could not roll back failed deployment beacon placement at {} {}",
                        level.dimension().location(), position);
            }
            return sendResult(source, result);
        });
    }

    private static int removeDeploymentBeacon(CommandSourceStack source, ServerLevel level,
                                               BlockPos position) {
        return withDeploymentService(source, service -> sendResult(source,
                service.removeBeacon(source, level, position)));
    }

    private static int placeVehicleDeployment(CommandSourceStack source, String factionId,
                                              ServerLevel level, BlockPos position, float yaw) {
        Faction faction = Faction.byId(factionId).orElse(null);
        if (faction == null) {
            source.sendFailure(Component.literal("无效阵营: " + factionId));
            return 0;
        }
        return withDeploymentService(source, service -> {
            BlockState previous = level.getBlockState(position);
            boolean existingBlock = previous.is(InfantryBlocks.VEHICLE_DEPLOYMENT.get());
            if (!existingBlock && !previous.isAir()) {
                source.sendFailure(Component.literal(
                        "目标坐标必须为空气或已有载具部署方块"));
                return 0;
            }
            Direction facing = Direction.fromYRot(yaw);
            BlockState desired = (existingBlock ? previous
                    : InfantryBlocks.VEHICLE_DEPLOYMENT.get().defaultBlockState())
                    .setValue(VehicleDeploymentBlock.FACING, facing);
            boolean stateChanged = !desired.equals(previous);
            if (stateChanged && !level.setBlock(position, desired, Block.UPDATE_ALL)) {
                source.sendFailure(Component.literal("无法在目标坐标放置载具部署方块"));
                return 0;
            }
            ActionResult result = service.bindVehicleDeployment(
                    source, faction, level, position);
            if (!result.success() && stateChanged
                    && !level.setBlock(position, previous, Block.UPDATE_ALL)) {
                com.wok.infantry.WokInfantryMod.LOGGER.error(
                        "Could not roll back failed vehicle deployment placement at {} {}",
                        level.dimension().location(), position);
            }
            return sendResult(source, result);
        });
    }

    private static int removeVehicleDeployment(CommandSourceStack source, ServerLevel level,
                                               BlockPos position) {
        return withDeploymentService(source, service -> sendResult(source,
                service.removeVehicleDeployment(source, level, position)));
    }

    private static SquadCallsign callsign(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context,
                                          String argument) {
        return SquadCallsign.byId(StringArgumentType.getString(context, argument)).orElse(null);
    }

    private static int squadAction(CommandSourceStack source, SquadCallsign callsign,
                                   SquadOperation operation) throws CommandSyntaxException {
        if (callsign == null) {
            source.sendFailure(Component.literal("无效小队呼号"));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        return withService(source, service -> sendResult(source,
                operation.apply(service, player, callsign)));
    }

    private static int playerAction(CommandSourceStack source, PlayerOperation operation)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withService(source, service -> sendResult(source,
                operation.apply(service, player)));
    }

    private static int targetAction(CommandSourceStack source, UUID targetId,
                                    TargetOperation operation) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withService(source, service -> sendResult(source,
                operation.apply(service, player, targetId)));
    }

    private static int withService(CommandSourceStack source,
                                   Function<BattleService, Integer> operation) {
        return BattleService.get(source.getServer()).map(operation).orElseGet(() -> {
            source.sendFailure(Component.literal("战局服务尚未启动"));
            return 0;
        });
    }

    private static int withDeploymentService(CommandSourceStack source,
                                             Function<DeploymentService, Integer> operation) {
        return DeploymentService.get(source.getServer()).map(operation).orElseGet(() -> {
            source.sendFailure(Component.literal("部署服务尚未启动"));
            return 0;
        });
    }

    private static int sendResult(CommandSourceStack source, ActionResult result) {
        if (result.success()) {
            source.sendSuccess(() -> Component.literal(result.message()), false);
            return 1;
        }
        source.sendFailure(Component.literal("[" + result.code().name() + "] " + result.message()));
        return 0;
    }

    @FunctionalInterface
    private interface SquadOperation {
        ActionResult apply(BattleService service, ServerPlayer player, SquadCallsign callsign);
    }

    @FunctionalInterface
    private interface PlayerOperation {
        ActionResult apply(BattleService service, ServerPlayer player);
    }

    @FunctionalInterface
    private interface TargetOperation {
        ActionResult apply(BattleService service, ServerPlayer player, UUID targetId);
    }

    @FunctionalInterface
    private interface DeploymentOperation {
        ActionResult apply(DeploymentService service, ServerPlayer player);
    }

}
