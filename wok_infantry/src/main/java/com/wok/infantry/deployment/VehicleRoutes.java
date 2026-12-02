package com.wok.infantry.deployment;

import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.block.DeploymentBeaconMode;
import com.wok.infantry.block.VehicleRouteBlock;
import com.wok.infantry.formation.VehicleDeploymentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Each dimension owns its named reinforcement pads, including ones outside loaded chunks. */
public final class VehicleRoutes extends SavedData {
    public static final int MAX_PER_SIDE = 64;
    private final Map<BlockPos, Route> routes = new LinkedHashMap<>();

    public record Route(UUID id, BlockPos pos, Faction side, String name, float yaw, VehicleDeploymentType type) {
        public Route(UUID id, BlockPos pos, Faction side, String name, float yaw) {
            this(id, pos, side, name, yaw, VehicleDeploymentType.LEGACY);
        }
    }

    public static VehicleRoutes get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VehicleRoutes::load, VehicleRoutes::new,
                "wok_vehicle_routes");
    }

    public Route at(BlockPos pos) { return routes.get(pos); }

    public List<Route> forSide(Faction side) {
        return routes.values().stream().filter(route -> route.side() == side).toList();
    }

    public ActionResult configure(ServerLevel level, BlockPos pos, Faction side,
                                  String requestedName, float yaw) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof VehicleRouteBlock block) || side == null || !Float.isFinite(yaw)
                || level.dimension().equals(DeploymentService.LOBBY_LEVEL)
                || level.dimension().equals(DeploymentService.HOLDING_LEVEL)) {
            return invalid("请选择战场内的载具增援出生方块");
        }
        var others = forSide(side).stream().filter(route -> !route.pos().equals(pos)).toList();
        if (others.size() >= MAX_PER_SIDE) return invalid("本阵营的增援路线已满");
        var sameType = others.stream().filter(route -> route.type() == block.type()).toList();
        String name = requestedName == null ? firstFreeName(sameType) : requestedName.strip();
        if (!validName(name)) return invalid("路线名称须为 1–40 个可显示字符");
        if (sameType.stream().anyMatch(r -> r.name().equalsIgnoreCase(name))) {
            return invalid("本阵营的同类型路线已使用该名称");
        }
        Route route = new Route(UUID.randomUUID(), pos.immutable(), side, name, yaw, block.type());
        var target = state.setValue(VehicleRouteBlock.MODE, DeploymentBeaconMode.fromFaction(side))
                .setValue(VehicleRouteBlock.FACING, Direction.fromYRot(yaw));
        if (!target.equals(state) && !level.setBlock(pos, target, 3)) {
            return invalid("路线方块未能更新，原标定已保留");
        }
        routes.put(route.pos(), route);
        setDirty();
        return ActionResult.ok("已保存 " + side.id() + " " + block.type().displayName() + "路线「" + name + "」，朝向 " + Math.round(yaw) + "°");
    }

    static String firstFreeName(List<Route> others) {
        var used = others.stream().map(Route::name).toList();
        int i = 1;
        while (used.contains(Integer.toString(i))) i++;
        return Integer.toString(i);
    }

    private static boolean validName(String name) {
        return !name.isBlank() && name.length() <= 40 && name.chars().noneMatch(Character::isISOControl);
    }

    private static ActionResult invalid(String reason) {
        return ActionResult.failure(ActionResult.Code.INVALID_DEPLOYMENT_POINT, reason);
    }

    public void remove(BlockPos pos) {
        if (routes.remove(pos) != null) setDirty();
    }

    public static VehicleRoutes load(CompoundTag root) {
        VehicleRoutes data = new VehicleRoutes();
        for (Tag value : root.getList("Routes", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) value;
            Faction side = Faction.byId(t.getString("Side")).orElse(null);
            VehicleDeploymentType type = t.contains("Type") ? VehicleDeploymentType.byId(t.getString("Type")).orElse(null)
                    : VehicleDeploymentType.LEGACY;
            if (type == null || side == null || !t.hasUUID("Id") || !t.contains("Pos", Tag.TAG_LONG)
                    || !validName(t.getString("Name")) || !Float.isFinite(t.getFloat("Yaw"))) continue;
            BlockPos pos = BlockPos.of(t.getLong("Pos"));
            var existing = data.forSide(side);
            if (existing.size() >= MAX_PER_SIDE || data.routes.containsKey(pos)
                    || existing.stream().anyMatch(r -> r.id().equals(t.getUUID("Id"))
                            || r.type() == type && r.name().equalsIgnoreCase(t.getString("Name")))) continue;
            data.routes.put(pos, new Route(t.getUUID("Id"), pos, side, t.getString("Name"), t.getFloat("Yaw"), type));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag root) {
        ListTag list = new ListTag();
        for (Route route : routes.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", route.id());
            t.putLong("Pos", route.pos().asLong());
            t.putString("Side", route.side().id());
            t.putString("Type", route.type().id());
            t.putString("Name", route.name());
            t.putFloat("Yaw", route.yaw());
            list.add(t);
        }
        root.put("Routes", list);
        return root;
    }
}
