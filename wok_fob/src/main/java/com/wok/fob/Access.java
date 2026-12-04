package com.wok.fob;

import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.server.FormationService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

record Access(Faction side, String formation, int limit, boolean leaders, boolean commanders) {
    static Access of(ServerPlayer p) {
        if (!active(p)) return null;
        var id = p.getUUID();
        var side = BattleService.get(p).flatMap(b -> b.factionOf(id)).orElse(null);
        var form = FormationService.get(p).flatMap(f -> f.selectedFormation(id)).orElse(null);
        if (side == null || form == null) return null;
        var policy = form.capabilities().outpost();
        if (!Rules.enabled(policy.enabled(), policy.maxActive())) return null;
        return new Access(side, form.id(), policy.maxActive(), policy.squadLeaderCanPlace(), policy.commanderCanPlace());
    }

    private static boolean active(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && DeploymentService.get(p)
                .map(d -> d.isActive(p.getUUID())).orElse(false);
    }

    boolean supervised(ServerLevel level, BlockPos center) {
        var battle = BattleService.get(level.getServer()).orElse(null);
        if (battle == null) return false;
        for (ServerPlayer p : level.players()) {
            double distance = center.distToCenterSqr(p.position());
            if (distance > 625) continue;
            var id = p.getUUID();
            if (Rules.supervises(battle.factionOf(id).orElse(null) == side, active(p),
                    battle.isSquadLeader(id), battle.isCommander(id), leaders, commanders, distance)) return true;
        }
        return false;
    }
}
