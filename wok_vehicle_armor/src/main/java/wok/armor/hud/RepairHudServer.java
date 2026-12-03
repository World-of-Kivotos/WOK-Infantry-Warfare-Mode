package wok.armor.hud;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static wok.armor.hud.RepairHudUpdate.Part;

public final class RepairHudServer {
    private static final Map<ServerPlayer, ActiveRepair> SESSIONS = new HashMap<>();

    private static final class ActiveRepair {
        final VehicleEntity vehicle;
        final OBB.Part area;
        final RepairHudSession session = new RepairHudSession();
        boolean clearPrevious;
        boolean visible;

        ActiveRepair(VehicleEntity vehicle, OBB.Part area, boolean clearPrevious) {
            this.vehicle = vehicle;
            this.area = area;
            this.clearPrevious = clearPrevious;
        }
    }

    public static int damagedParts(VehicleEntity vehicle, OBB.Part area) {
        return switch (area) {
            case WHEEL_LEFT -> damaged(Part.LEFT_TRACK, vehicle.getLeftWheelHealth(), vehicle.getLeftWheelMaxHealth());
            case WHEEL_RIGHT -> damaged(Part.RIGHT_TRACK, vehicle.getRightWheelHealth(), vehicle.getRightWheelMaxHealth());
            default -> damaged(Part.TURRET, vehicle.getTurretHealth(), vehicle.getTurretMaxHealth())
                | damaged(Part.MAIN_ENGINE, vehicle.getMainEngineHealth(), vehicle.getMainEngineMaxHealth())
                | damaged(Part.SUB_ENGINE, vehicle.getSubEngineHealth(), vehicle.getSubEngineMaxHealth());
        };
    }

    public static void note(ServerPlayer player, VehicleEntity vehicle, OBB.Part area, int damagedParts, long tick) {
        ActiveRepair active = SESSIONS.get(player);
        if (active == null || active.vehicle != vehicle || active.area != area || active.session.expired(tick)) {
            boolean clearPrevious = active != null && (active.visible || active.clearPrevious);
            if (damagedParts == 0 && !clearPrevious) {
                SESSIONS.remove(player);
                return;
            }
            active = new ActiveRepair(vehicle, area, clearPrevious);
            SESSIONS.put(player, active);
        }
        active.session.stroke(damagedParts, tick);
    }

    public static void endTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var iterator = SESSIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            ServerPlayer player = entry.getKey();
            ActiveRepair active = entry.getValue();
            VehicleEntity vehicle = active.vehicle;
            if (player.m_20194_() != event.getServer() || player.m_213877_()) {
                iterator.remove();
                continue;
            }
            long tick = player.m_9236_().m_46467_();
            if (active.session.expired(tick)) {
                iterator.remove();
                continue;
            }
            if (vehicle.m_213877_() || vehicle.isWreck() || vehicle.m_9236_() != player.m_9236_()) {
                RepairHudNetwork.send(player, RepairHudUpdate.CLEAR);
                iterator.remove();
                continue;
            }
            // Read after all repair strokes in this tick so active welders share the same authoritative health.
            var rows = active.session.next(tick, mask -> readParts(vehicle, mask));
            if (rows != null && !rows.isEmpty()) {
                RepairHudNetwork.send(player, new RepairHudUpdate(vehicle.m_19879_(), vehicle.m_20148_(), rows));
                active.visible = true;
            } else if (active.clearPrevious || rows != null) {
                RepairHudNetwork.send(player, RepairHudUpdate.CLEAR);
                active.visible = false;
            }
            active.clearPrevious = false;
        }
    }

    private static int damaged(Part part, float health, float max) {
        return max > 0 && health < max ? part.mask() : 0;
    }

    private static List<RepairHudUpdate.Reading> readParts(VehicleEntity vehicle, int mask) {
        List<RepairHudUpdate.Reading> rows = new ArrayList<>(3);
        for (Part part : Part.values()) {
            if ((mask & part.mask()) == 0) continue;
            float max = switch (part) {
                case LEFT_TRACK -> vehicle.getLeftWheelMaxHealth();
                case RIGHT_TRACK -> vehicle.getRightWheelMaxHealth();
                case TURRET -> vehicle.getTurretMaxHealth();
                case MAIN_ENGINE -> vehicle.getMainEngineMaxHealth();
                case SUB_ENGINE -> vehicle.getSubEngineMaxHealth();
            };
            if (!(max > 0)) continue;
            float health = switch (part) {
                case LEFT_TRACK -> vehicle.getLeftWheelHealth();
                case RIGHT_TRACK -> vehicle.getRightWheelHealth();
                case TURRET -> vehicle.getTurretHealth();
                case MAIN_ENGINE -> vehicle.getMainEngineHealth();
                case SUB_ENGINE -> vehicle.getSubEngineHealth();
            };
            rows.add(new RepairHudUpdate.Reading(part, RepairHudUpdate.progress(health, max)));
        }
        return rows;
    }

    private RepairHudServer() {}
}
