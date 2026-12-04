package com.wok.infantry.support;

import com.wok.infantry.formation.FormationDefinition;
import com.wok.infantry.formation.FormationSupportPolicy;
import com.wok.infantry.formation.vehicle.VehicleReinforcements;

import java.util.LinkedHashSet;
import java.util.List;

/** Shared catalog for formation details and the tablet. Never rewrite saved assignments. */
public record FormationSupports(List<String> ids, String emptyMessage) {
    public static boolean eligible(FormationDefinition formation, String id) {
        return formation != null && (!"wok_commander_support:millennium_f15ex_jdam_1000lb".equals(id)
                || "millennium_seminar_mobile".equals(formation.id()));
    }

    public static FormationSupports resolve(FormationDefinition formation, List<String> registered) {
        String prefix = "screen.wok_infantry.map.support.";
        if (formation == null) {
            return new FormationSupports(List.of(), prefix + "unassigned");
        }
        var policy = formation.capabilities().support();
        if (policy.mode() == FormationSupportPolicy.Mode.NONE
                || (policy.mode() == FormationSupportPolicy.Mode.ALLOW_LIST && policy.allowList().isEmpty())) {
            return new FormationSupports(List.of(), prefix + "not_assigned");
        }
        String vehicle = VehicleReinforcements.ID.toString();
        var offered = new LinkedHashSet<>(registered);
        offered.removeIf(id -> !eligible(formation, id));
        offered.remove(vehicle);
        if (VehicleReinforcements.offered(formation)) {
            offered.add(vehicle);
        }
        if (policy.mode() == FormationSupportPolicy.Mode.ALL) {
            return new FormationSupports(List.copyOf(offered), offered.isEmpty() ? prefix + "empty" : "");
        }
        var ids = policy.allowList().stream().filter(offered::contains).distinct().toList();
        return new FormationSupports(ids, ids.isEmpty() ? prefix + "missing_assignment" : "");
    }
}
