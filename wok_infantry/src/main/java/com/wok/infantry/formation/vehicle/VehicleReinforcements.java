package com.wok.infantry.formation.vehicle;

import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.CombatantStatus;
import com.wok.infantry.battle.tickets.TicketService;
import com.wok.infantry.block.VehicleRouteBlock;
import com.wok.infantry.deployment.DeploymentPhase;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.deployment.VehicleRoutes;
import com.wok.infantry.formation.FactionDefinition;
import com.wok.infantry.formation.FormationDefinition;
import com.wok.infantry.formation.FormationVehicleDefinition;
import com.wok.infantry.formation.VehicleDeploymentType;
import com.wok.infantry.server.FormationService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public final class VehicleReinforcements {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("wok_infantry", "vehicle_reinforcement");
    public record Slot(String id, String name, String status, VehicleDeploymentType type) {}
    public record Path(UUID id, String name, VehicleDeploymentType type) {}
    public record View(UUID session, long generation, String faction, String formation, List<Slot> slots, List<Path> paths) {
        public List<Path> pathsFor(Slot slot) {
            if (slot == null) return List.of();
            var type = routeTypeFor(slot.type(), paths.stream().map(Path::type).toList());
            return paths.stream().filter(path -> path.type() == type).toList();
        }
    }

    /** Prefer the vehicle's exact route class. Existing universal routes serve unmigrated maps. */
    static VehicleDeploymentType routeTypeFor(VehicleDeploymentType vehicle, List<VehicleDeploymentType> offered) {
        return offered.contains(vehicle) ? vehicle : VehicleDeploymentType.LEGACY;
    }

    private VehicleReinforcements() {}

    public static boolean offered(FormationDefinition formation) {
        return formation != null && formation.capabilities().support().allows(ID.toString())
                && formation.vehicles().stream().anyMatch(FormationVehicleDefinition::commanderCall);
    }

    private record Context(UUID session, FormationService formations, FactionDefinition faction,
                           FormationDefinition formation) {}

    private static Context context(ServerPlayer player) {
        var server = player.server;
        var deployment = DeploymentService.get(server).orElse(null);
        var battle = BattleService.get(server).orElse(null);
        var formations = FormationService.get(server).orElse(null);
        UUID id = player.getUUID();
        if (battle == null || formations == null || deployment == null || !battle.isCommander(id)
                || deployment.phase(id) != DeploymentPhase.ACTIVE || !player.isAlive() || player.isSpectator()
                || CombatantStatus.isDowned(player) || TicketService.finished(server)
                || player.level().dimension().equals(DeploymentService.LOBBY_LEVEL)
                || player.level().dimension().equals(DeploymentService.HOLDING_LEVEL)) return null;
        var faction = formations.selectedFaction(id).orElse(null);
        var formation = formations.selectedFormation(id).orElse(null);
        return faction == null || !offered(formation) ? null
                : new Context(deployment.sessionId(), formations, faction, formation);
    }

    public static View view(ServerPlayer player) {
        Context ctx = context(player);
        if (ctx == null) return null;
        var slots = ctx.formation().vehicles().stream().filter(FormationVehicleDefinition::commanderCall)
                .map(v -> new Slot(v.id(), v.displayName(), status(player, key(ctx, v)), v.deploymentType())).toList();
        var paths = VehicleRoutes.get(player.serverLevel()).forSide(ctx.faction().battleSide()).stream()
                .map(route -> new Path(route.id(), route.name(), route.type())).toList();
        return new View(ctx.session(), ctx.formations().generation(), ctx.faction().id(), ctx.formation().id(), slots, paths);
    }

    private static VehicleAllocationKey key(Context ctx, FormationVehicleDefinition vehicle) {
        return new VehicleAllocationKey(ctx.session(), ctx.faction().id(), ctx.formation().id(), vehicle.id());
    }

    private static String status(ServerPlayer player, VehicleAllocationKey key) {
        var allocations = VehicleAllocationSavedData.get(player.server);
        var losses = VehicleReplenishmentSavedData.get(player.server);
        if (allocations.quarantined() || !losses.status().success()) return "载具台账不可用";
        if (allocations.contains(key)) return "已部署";
        var loss = losses.entry(key);
        if (loss == null) return "";
        if (loss.readyAtTick() < 0) return "本局已耗尽";
        long remaining = loss.readyAtTick() - player.server.overworld().getGameTime();
        return remaining <= 0 ? "" : "补充中 · " + ((remaining - 1) / 20 + 1) + " 秒";
    }

    public static ActionResult call(ServerPlayer player, UUID session, long generation,
                                    String factionId, String formationId, String slotId, UUID pathId) {
        Context ctx = context(player);
        if (ctx == null) return denied("只有战场上已获编制授权的指挥官可以呼叫增援");
        if (!ctx.session().equals(session) || ctx.formations().generation() != generation
                || !ctx.faction().id().equals(factionId) || !ctx.formation().id().equals(formationId)) {
            return denied("战局或编制已变更，请重新选择");
        }
        var world = player.serverLevel();
        var data = VehicleRoutes.get(world);
        var availableRoutes = data.forSide(ctx.faction().battleSide());
        var route = availableRoutes.stream().filter(r -> r.id().equals(pathId)).findFirst().orElse(null);
        var vehicle = ctx.formation().findVehicle(slotId).orElse(null);
        if (vehicle == null || !vehicle.commanderCall() || route == null) return denied("载具或路线已变更");
        var allowedType = routeTypeFor(vehicle.deploymentType(), availableRoutes.stream().map(VehicleRoutes.Route::type).toList());
        if (route.type() != allowedType) return denied("请选择与" + vehicle.deploymentType().displayName() + "匹配的路线");
        String unavailable = status(player, key(ctx, vehicle));
        if (!unavailable.isEmpty()) return denied(unavailable);
        // Load the authorized physical pad, including adjacent chunks for a large vehicle's footprint.
        int cx = route.pos().getX() >> 4, cz = route.pos().getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) world.getChunk(x, z);
        }
        var state = world.getBlockState(route.pos());
        if (!(state.getBlock() instanceof VehicleRouteBlock pad) || pad.type() != route.type()
                || state.getValue(VehicleRouteBlock.MODE).faction().orElse(null) != ctx.faction().battleSide()) {
            data.remove(route.pos());
            return denied("出生方块已失效");
        }
        var spec = new VehicleAllocationSpec(vehicle.id(), vehicle.entityId(), 0, 0, 0, 0);
        var request = new VehicleDeploymentRequest(ctx.session(), factionId, formationId, world.dimension().location(),
                Vec3.atBottomCenterOf(route.pos().above()), route.yaw(), List.of(spec));
        ActionResult result = ctx.formations().deployReinforcement(request);
        if (!result.success()) return result;
        VehicleReplenishmentSavedData.get(player.server).remove(key(ctx, vehicle));
        return ActionResult.ok(vehicle.displayName() + " 已部署至「" + route.name() + "」");
    }

    private static ActionResult denied(String message) {
        return ActionResult.failure(ActionResult.Code.INVALID_TARGET, message);
    }
}
