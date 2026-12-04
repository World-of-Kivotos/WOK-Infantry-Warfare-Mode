package com.wok.infantry.deployment;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RallyPlacementTest {
    private final UUID leader = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @Test void leaderAloneCannotPlace() {
        assertFalse(RallyPlacement.supports(leader, leader, true, true, true, 0));
    }

    @Test void otherSquadsAndOpposingSameCallsignDoNotCount() {
        assertFalse(RallyPlacement.supports(leader, other, true, false, true, 1));
        assertFalse(RallyPlacement.supports(leader, other, false, true, true, 1));
    }

    @Test void activeSquadmateCountsThroughExactlyTwentyFiveBlocks() {
        assertTrue(RallyPlacement.supports(leader, other, true, true, true, 1));
        assertTrue(RallyPlacement.supports(leader, other, true, true, true, 625));
        assertFalse(RallyPlacement.supports(leader, other, true, true, true, 625.01));
        assertFalse(RallyPlacement.supports(leader, other, true, true, false, 1));
    }
}
