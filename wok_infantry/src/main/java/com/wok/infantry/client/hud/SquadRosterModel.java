package com.wok.infantry.client.hud;

import com.wok.infantry.battle.MemberState;
import com.wok.infantry.battle.MemberView;
import com.wok.infantry.battle.SquadView;
import com.wok.infantry.client.screen.TacticalBoardTheme;
import com.wok.infantry.client.screen.TextFit;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Shared member states and the transparent, three-column field roster. */
public final class SquadRosterModel {
    public static final int NAME_X = 12;
    private static final int GAP = 7;
    private static final int RIGHT_INSET = 3;

    public static final String DOWNED_KEY = "hud.wok_infantry.member.downed";
    public static final String DEAD_KEY = "hud.wok_infantry.member.dead";
    public static final String WAITING_KEY = "hud.wok_infantry.member.waiting";
    public static final String WAITING_SHORT_KEY = "hud.wok_infantry.member.waiting_short";
    public static final String OFFLINE_KEY = "hud.wok_infantry.member.offline";

    private SquadRosterModel() {
    }

    /** Dot colour, hollow dot, and the status word keys of a member state (null = no word). */
    public record StatusStyle(int color, boolean hollow, String tagKey, String shortTagKey) {
        public boolean hasTag() {
            return tagKey != null;
        }
    }

    /**
     * Status dot of each state: deployed green, downed orange, dead red, waiting to deploy a
     * hollow neutral dot, offline gray. Every state but "deployed" also writes its word, so the
     * roster never relies on colour alone.
     */
    public static StatusStyle style(MemberState state) {
        MemberState safe = state == null ? MemberState.OFFLINE : state;
        return switch (safe) {
            case DEPLOYED -> new StatusStyle(TacticalBoardTheme.SUCCESS_B, false, null, null);
            case DOWNED -> new StatusStyle(TacticalBoardTheme.ACCENT_B, false, DOWNED_KEY,
                    DOWNED_KEY);
            case DEAD -> new StatusStyle(TacticalBoardTheme.DANGER_B, false, DEAD_KEY, DEAD_KEY);
            case WAITING -> new StatusStyle(TacticalBoardTheme.NEUTRAL_B, true, WAITING_KEY,
                    WAITING_SHORT_KEY);
            case OFFLINE -> new StatusStyle(TacticalBoardTheme.OFFLINE, false, OFFLINE_KEY,
                    OFFLINE_KEY);
        };
    }

    /** Name colour: offline gray, dead muted red, everyone else light. */
    public static int nameColor(MemberState state) {
        if (state == MemberState.OFFLINE) {
            return TacticalBoardTheme.OFFLINE;
        }
        if (state == MemberState.DEAD) {
            return TacticalHud.mix(TacticalBoardTheme.LIGHT_MUTED, TacticalBoardTheme.DANGER_B, 0.3D);
        }
        return TacticalBoardTheme.LIGHT;
    }

    public record Row(MemberState state, String name, String className) {}

    public record Roster(List<Row> rows, int classX, int viewerIndex) {
        public Roster {
            rows = List.copyOf(rows);
        }
    }

    /** Reserve the actual class width, including for dead and undeployed members. */
    public static Roster build(SquadView squad, UUID viewerId, boolean narrow,
                               Function<MemberView, String> className, ToIntFunction<String> width) {
        int right = WokHudLayout.rosterWidth(narrow) - RIGHT_INSET;
        List<MemberView> members = squad.members().stream().limit(WokHudLayout.MAX_ROSTER_ROWS).toList();
        List<String> classes = members.stream()
                .map(member -> Objects.requireNonNullElse(className.apply(member), ""))
                .map(text -> TextFit.fitPlain(text.isBlank() ? "—" : text, right / 3, width).text())
                .toList();
        int classWidth = classes.stream().mapToInt(width).max().orElse(0);
        int nameRoom = right - classWidth - GAP - NAME_X;
        int widest = 0;
        int viewer = 0;
        List<Row> rows = new ArrayList<>(members.size());
        for (int i = 0; i < members.size(); i++) {
            MemberView member = members.get(i);
            if (member.playerId().equals(viewerId)) {
                viewer = i;
            }
            String name = TextFit.fitPlain(member.name(), nameRoom, width).text();
            widest = Math.max(widest, width.applyAsInt(name));
            rows.add(new Row(member.state(), name, classes.get(i)));
        }
        return new Roster(rows, NAME_X + widest + GAP, viewer);
    }
}
