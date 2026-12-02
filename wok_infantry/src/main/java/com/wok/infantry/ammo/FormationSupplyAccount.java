package com.wok.infantry.ammo;

import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.formation.FormationSupplyPolicy;
import com.wok.infantry.server.FormationService;
import net.minecraft.server.level.ServerPlayer;
import java.util.UUID;

public record FormationSupplyAccount(FormationSupplyPolicy policy, FormationSupplyLedger ledger,
                                     UUID session, String key) {
    public static FormationSupplyAccount forPlayer(ServerPlayer player) {
        var formations = FormationService.get(player).orElse(null);
        var formation = formations == null ? null : formations.selectedFormation(player.getUUID()).orElse(null);
        if (formation == null) return new FormationSupplyAccount(new FormationSupplyPolicy(), null, null, "");
        var faction = formations.selectedFaction(player.getUUID()).orElseThrow();
        var deployment = DeploymentService.get(player).orElseThrow();
        return new FormationSupplyAccount(formation.supply(), FormationSupplyLedger.get(player.server),
                deployment.sessionId(), faction.id() + "/" + formation.id());
    }

    public int remaining() {
        return ledger == null ? Integer.MAX_VALUE : ledger.remaining(session, key, policy.budget());
    }

    public void consume(int points) {
        if (ledger != null) ledger.consume(session, key, policy.budget(), points);
    }
}
