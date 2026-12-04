package com.wok.infantry.battle;

import java.util.Locale;
import java.util.Optional;

/** Fixed squad slots. The first four slots are infantry, the last two are vehicle crews. */
public enum SquadCallsign {
    ALPHA("alpha"),
    BRAVO("bravo"),
    CHARLIE("charlie"),
    DELTA("delta"),
    ECHO("echo"),
    FOXTROT("foxtrot");

    public boolean vehicleSquad() {
        return this == ECHO || this == FOXTROT;
    }

    public boolean rallyEligible(String formationId) {
        return !"millennium_seminar_mobile".equals(formationId) || !vehicleSquad();
    }

    // Old five-squad catalogs used Echo as an eight-person infantry slot.
    // Persistence and the wire codec run before the formation-specific cap is known.
    public int storageLimit() {
        return this == ECHO ? 8 : maxMembers();
    }

    public int maxMembers() {
        return vehicleSquad() ? BattleRules.VEHICLE_SQUAD_CAPACITY : BattleRules.SQUAD_CAPACITY;
    }

    private final String id;

    SquadCallsign(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<SquadCallsign> byId(String id) {
        if (id == null) {
            return Optional.empty();
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (SquadCallsign callsign : values()) {
            if (callsign.id.equals(normalized) || callsign.name().equalsIgnoreCase(normalized)) {
                return Optional.of(callsign);
            }
        }
        return Optional.empty();
    }
}
