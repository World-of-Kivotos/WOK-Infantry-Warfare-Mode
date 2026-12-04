package com.wok.infantry.stamina;

import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.battle.SquadCallsign;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.integration.bodyhealth.BodyHealthServerBridge;
import com.wok.infantry.integration.downed.DownedStateBridge;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** One runtime per player. Neither the speed modifier nor partial healing survives respawn. */
public final class ForestRanger {
    private final WoodlandAccess woodland = new WoodlandAccess();
    private static final UUID SPEED = UUID.fromString("9778945b-9b09-4175-bbb3-fb7a3fef294c");
    private int healingTicks;

    public static boolean isRanger(Faction side, String formation, SquadCallsign squad) {
        return side == Faction.BLUE && "gehenna_jager".equals(formation) && squad == SquadCallsign.DELTA;
    }

    boolean active(ServerPlayer player, boolean enabled) {
        if (!enabled || !FormationBuffs.current().forest().enabled() || !eligible(player)) {
            woodland.reset();
            return false;
        }
        return woodland.contains(player.serverLevel(), player.blockPosition());
    }

    private static boolean eligible(ServerPlayer player) {
        UUID id = player.getUUID();
        BattleService battle = BattleService.get(player).orElse(null);
        if (battle == null) return false;
        SquadCallsign squad = battle.squadOf(id).orElse(null);
        return squad == SquadCallsign.DELTA
                && isRanger(battle.factionOf(id).orElse(null), battle.formationOf(id).orElse(null), squad)
                && DeploymentService.get(player).filter(service -> service.isActive(id)).isPresent()
                && !DownedStateBridge.isDowned(player);
    }

    float tick(ServerPlayer player, boolean active) {
        var config = FormationBuffs.current().forest();
        active = active && config.enabled();
        BuffSpeed.set(player, SPEED, "wok_infantry.ranger", active ? config.speed() : 0);
        if (!active) {
            healingTicks = 0;
            return 1.0F;
        }
        if (++healingTicks >= config.interval()) {
            healingTicks = 0;
            float amount = BodyHealthServerBridge.oneHealthPoint() * config.heal();
            if (amount > 0) player.heal(amount);
        }
        return config.recovery();
    }
}
