package com.wok.infantry.deployment;

import com.wok.infantry.battle.SquadCallsign;
import com.wok.infantry.formation.FormationConfigData;
import com.wok.infantry.support.FormationSupports;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MobileFormationTest {
    private static final String MOBILE = "millennium_seminar_mobile";
    @Test void oneRallyForEachInfantrySquad() {
        var f = FormationConfigData.defaultConfig().findFormation("academy", MOBILE).orElseThrow();
        assertFalse(f.capabilities().outpost().enabled());
        assertTrue(f.capabilities().rally().enabled());
        assertEquals(1, f.capabilities().rally().maxActive());
        assertEquals(List.of("alpha","bravo","charlie","delta"), f.squads().stream()
                .map(s -> s.callsign()).filter(s -> SquadCallsign.byId(s).orElseThrow().rallyEligible(MOBILE)).toList());
        assertTrue(SquadCallsign.ECHO.rallyEligible("default"));
    }
    @Test void exclusiveSupportRequiresMobileFormation() {
        var data = FormationConfigData.defaultConfig();
        var mobile = data.findFormation("academy", MOBILE).orElseThrow();
        var other = data.findFormation("academy", "default").orElseThrow();
        String id = "wok_commander_support:millennium_f15ex_jdam_1000lb";
        assertTrue(FormationSupports.eligible(mobile, id));
        assertFalse(FormationSupports.eligible(other, id));
        assertEquals(List.of(id), FormationSupports.resolve(mobile, List.of(id)).ids());
        assertTrue(FormationSupports.resolve(other, List.of(id)).ids().isEmpty());
    }
}
