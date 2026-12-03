package com.wok.infantry.stamina;

import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.battle.SquadCallsign;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.integration.bodyhealth.BodyHealthServerBridge;
import com.wok.infantry.integration.downed.DownedStateBridge;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.biome.Biome;

import java.util.UUID;

/** One runtime per player. Neither the speed modifier nor partial healing survives respawn. */
public final class ForestRanger {
    static final TagKey<Biome> WOODLAND = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("wok_infantry", "ranger_woodland"));
    private static final AttributeModifier SPEED = new AttributeModifier(
            UUID.fromString("9778945b-9b09-4175-bbb3-fb7a3fef294c"), "wok_infantry.ranger",
            0.12D, AttributeModifier.Operation.MULTIPLY_TOTAL);
    private int healingTicks;

    public static boolean isRanger(Faction side, String formation, SquadCallsign squad) {
        return side == Faction.BLUE && "gehenna_jager".equals(formation) && squad == SquadCallsign.DELTA;
    }

    static boolean active(ServerPlayer player) {
        UUID id = player.getUUID();
        BattleService battle = BattleService.get(player).orElse(null);
        if (battle == null) return false;
        SquadCallsign squad = battle.squadOf(id).orElse(null);
        return squad == SquadCallsign.DELTA
                && isRanger(battle.factionOf(id).orElse(null), battle.formationOf(id).orElse(null), squad)
                && DeploymentService.get(player).filter(service -> service.isActive(id)).isPresent()
                && !DownedStateBridge.isDowned(player)
                && player.level().getBiome(player.blockPosition()).is(WOODLAND);
    }

    float tick(ServerPlayer player, boolean active) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean applied = speed.getModifier(SPEED.getId()) != null;
            if (active && !applied) speed.addTransientModifier(SPEED);
            if (!active && applied) speed.removeModifier(SPEED.getId());
        }
        if (!active) {
            healingTicks = 0;
            return 1.0F;
        }
        if (++healingTicks >= 20) {
            healingTicks = 0;
            // Body health keeps the vanilla bar full even when a limb needs healing.
            float amount = BodyHealthServerBridge.oneHealthPoint();
            if (amount > 0) player.heal(amount);
        }
        return 1.25F;
    }
}
