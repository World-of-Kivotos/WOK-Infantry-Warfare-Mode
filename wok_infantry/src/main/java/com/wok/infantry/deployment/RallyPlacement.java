package com.wok.infantry.deployment;

import java.util.UUID;

final class RallyPlacement {
    private RallyPlacement() {}

    static boolean supports(UUID leader, UUID member, boolean sameFaction, boolean sameSquad,
                            boolean active, double distanceSquared) {
        return !leader.equals(member) && sameFaction && sameSquad && active
                && distanceSquared <= 25.0 * 25.0;
    }
}
