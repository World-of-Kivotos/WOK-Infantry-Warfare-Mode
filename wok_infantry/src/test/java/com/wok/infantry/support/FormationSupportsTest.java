package com.wok.infantry.support;

import com.wok.infantry.formation.FormationCapabilityProfile;
import com.wok.infantry.formation.FormationCategory;
import com.wok.infantry.formation.FormationDefinition;
import com.wok.infantry.formation.FormationSupportPolicy;
import com.wok.infantry.formation.FormationVehicleDefinition;
import com.wok.infantry.formation.vehicle.VehicleReinforcements;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.wok.infantry.formation.FormationSupportPolicy.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class FormationSupportsTest {
    private static final String VEHICLE = VehicleReinforcements.ID.toString();

    private FormationDefinition formation(FormationSupportPolicy.Mode mode, List<String> ids, boolean slot) {
        var caps = new FormationCapabilityProfile(null, null, null, new FormationSupportPolicy(mode, ids));
        var vehicles = slot ? List.of(new FormationVehicleDefinition()
                .withSpawnEvent(FormationVehicleDefinition.COMMANDER_CALL)) : List.<FormationVehicleDefinition>of();
        return new FormationDefinition("test", "Test", "", FormationCategory.INFANTRY,
                true, 40, caps, List.of(), List.of(), vehicles);
    }

    @Test
    void fixedOrderSurvivesMissingAddonAndRestoresWithoutEditingAssignments() {
        var ids = List.of("test:b", "test:optional", "test:a");
        var formation = formation(ALLOW_LIST, ids, false);
        assertEquals(List.of("test:b", "test:a"), FormationSupports.resolve(formation,
                List.of("test:a", "test:b", "test:other")).ids());
        assertEquals(ids, formation.capabilities().support().allowList());
        assertEquals(ids, FormationSupports.resolve(formation, ids).ids());
    }

    @Test
    void reinforcementRequiresBothAssignmentAndSlot() {
        assertTrue(FormationSupports.resolve(formation(ALLOW_LIST, List.of(VEHICLE), false),
                List.of(VEHICLE)).ids().isEmpty());
        assertTrue(FormationSupports.resolve(formation(NONE, List.of(), true), List.of()).ids().isEmpty());
        assertEquals(List.of(VEHICLE), FormationSupports.resolve(
                formation(ALLOW_LIST, List.of(VEHICLE), true), List.of()).ids());
        assertEquals(List.of("test:a", VEHICLE), FormationSupports.resolve(
                formation(ALL, List.of(), true), List.of("test:a")).ids());
    }

    @Test
    void emptyReasonsReachTabletAndInvalidateSnapshotEvenWithoutOptions() {
        var reasons = List.of(
                FormationSupports.resolve(null, List.of()),
                FormationSupports.resolve(formation(NONE, List.of(), false), List.of("test:a")),
                FormationSupports.resolve(formation(ALLOW_LIST, List.of("test:b"), false), List.of("test:a")),
                FormationSupports.resolve(formation(ALL, List.of(), false), List.of()));
        var views = reasons.stream().map(r -> SupportService.mergeMissionOptions(
                10L, List.of(), List.of(), r.emptyMessage())).toList();
        assertEquals(List.of("unassigned", "not_assigned", "missing_assignment", "empty"),
                views.stream().map(v -> v.serviceMessage().replace("screen.wok_infantry.map.support.", "")).toList());
        assertEquals(4L, views.stream().map(SupportView::structuralRevision).distinct().count());
    }
}
