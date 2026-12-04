package com.wok.infantry.client.hud;

import com.wok.infantry.battle.MemberState;
import com.wok.infantry.battle.MemberView;
import com.wok.infantry.battle.SquadCallsign;
import com.wok.infantry.battle.SquadView;
import com.wok.infantry.client.hud.SquadRosterModel.Roster;
import com.wok.infantry.client.hud.SquadRosterModel.Row;
import com.wok.infantry.client.hud.SquadRosterModel.StatusStyle;
import com.wok.infantry.client.screen.TacticalBoardTheme;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SquadRosterModelTest {
    private static final UUID VIEWER = new UUID(0L, 1L);

    @Test
    void everyMemberStateHasItsOwnDotAndWord() {
        StatusStyle deployed = SquadRosterModel.style(MemberState.DEPLOYED);
        assertEquals(TacticalBoardTheme.SUCCESS_B, deployed.color());
        assertFalse(deployed.hollow());
        assertFalse(deployed.hasTag(), "a deployed member shows health and class instead");

        StatusStyle downed = SquadRosterModel.style(MemberState.DOWNED);
        assertEquals(TacticalBoardTheme.ACCENT_B, downed.color());
        assertEquals(SquadRosterModel.DOWNED_KEY, downed.tagKey());

        StatusStyle dead = SquadRosterModel.style(MemberState.DEAD);
        assertEquals(TacticalBoardTheme.DANGER_B, dead.color());
        assertEquals(SquadRosterModel.DEAD_KEY, dead.tagKey());

        StatusStyle waiting = SquadRosterModel.style(MemberState.WAITING);
        assertEquals(TacticalBoardTheme.NEUTRAL_B, waiting.color());
        assertTrue(waiting.hollow(), "waiting to deploy is the only hollow dot");
        assertEquals(SquadRosterModel.WAITING_SHORT_KEY, waiting.shortTagKey());

        StatusStyle offline = SquadRosterModel.style(MemberState.OFFLINE);
        assertEquals(TacticalBoardTheme.OFFLINE, offline.color());
        assertEquals(SquadRosterModel.OFFLINE_KEY, offline.tagKey());

        assertEquals(5, List.of(deployed.color(), downed.color(), dead.color(), waiting.color(),
                offline.color()).stream().distinct().count(), "five distinct dot colours");
    }

    @Test
    void namesAreGrayOfflineAndReddishWhenDead() {
        assertEquals(TacticalBoardTheme.OFFLINE, SquadRosterModel.nameColor(MemberState.OFFLINE));
        assertEquals(0xFFB49792, SquadRosterModel.nameColor(MemberState.DEAD));
        assertEquals(TacticalBoardTheme.LIGHT, SquadRosterModel.nameColor(MemberState.DOWNED));
        assertEquals(TacticalBoardTheme.LIGHT, SquadRosterModel.nameColor(MemberState.WAITING));
    }

    @Test
    void allStatesKeepTheirClassAndFitBesideLongIds() {
        SquadView squad = squad(8,
                member(2, "LongName_012345678901234567890", MemberState.DEAD, -1, false, false),
                member(1, "Viewer", MemberState.WAITING, -1, true, true),
                member(3, "Offline", MemberState.OFFLINE, -1, false, false),
                member(4, "Down", MemberState.DOWNED, 0, false, false));
        for (boolean narrow : List.of(true, false)) {
            Roster roster = SquadRosterModel.build(squad, VIEWER, narrow, m -> "突击兵", HudTestSupport::width);
            assertEquals(1, roster.viewerIndex());
            assertEquals(4, roster.rows().size());
            assertTrue(roster.rows().get(0).name().endsWith("…"));
            for (Row row : roster.rows()) {
                assertEquals("突击兵", row.className());
                assertTrue(SquadRosterModel.NAME_X + HudTestSupport.width(row.name()) < roster.classX());
                assertTrue(roster.classX() + HudTestSupport.width(row.className()) <= WokHudLayout.rosterWidth(narrow));
            }
        }
    }

    private static SquadView squad(int capacity, MemberView... members) {
        return new SquadView(SquadCallsign.ALPHA, members[0].playerId(), List.of(members), capacity);
    }

    private static MemberView member(long id, String name, MemberState state, float ratio,
                                     boolean leader, boolean commander) {
        boolean online = state != MemberState.OFFLINE;
        boolean alive = state == MemberState.DEPLOYED || state == MemberState.DOWNED;
        return new MemberView(new UUID(0L, id), name, online, alive, 20.0F, 20.0F, leader,
                commander, SquadCallsign.ALPHA, "assault", state, ratio);
    }
}
