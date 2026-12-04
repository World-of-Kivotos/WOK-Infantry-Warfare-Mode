package com.wok.infantry.stamina;

import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.integration.downed.DownedStateBridge;
import com.wok.infantry.integration.sbw.SbwVehicleAmmoAdapter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = WokInfantryMod.MOD_ID)
public final class MobileRanger {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, WokInfantryMod.MOD_ID);
    public static final RegistryObject<MobEffect> RANGER = EFFECTS.register("mobile_ranger",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x99eb70) {});
    private static final UUID SPEED = UUID.fromString("8e1d5251-3014-4395-81db-41251cc41f38");
    // Mount events precede the actual transition. Check the final seat state on the server.
    private static final Set<ServerPlayer> pending = Collections.newSetFromMap(new WeakHashMap<>());

    private static boolean eligible(ServerPlayer player) {
        var id = player.getUUID();
        var battle = BattleService.get(player).orElse(null);
        return player.isAlive() && !player.isSpectator() && battle != null
                && battle.factionOf(id).orElse(null) == Faction.BLUE
                && battle.formationOf(id).filter("millennium_seminar_mobile"::equals).isPresent()
                && DeploymentService.get(player).filter(service -> service.isActive(id)).isPresent()
                && !DownedStateBridge.isDowned(player);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dismount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityMounting() instanceof ServerPlayer player)
                || event.getEntityBeingMounted() == null) return;
        var mount = event.getEntityBeingMounted();
        if ((SbwVehicleAmmoAdapter.isVehicle(mount) || SbwVehicleAmmoAdapter.isVehicle(mount.getRootVehicle()))
                && eligible(player)) pending.add(player);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var config = FormationBuffs.current().mobile();
        if (pending.remove(player) && config.enabled() && !player.isPassenger() && eligible(player)) {
            player.addEffect(new MobEffectInstance(RANGER.get(), config.duration(), 0, false, false, true));
            grant(player, MobEffects.DAMAGE_RESISTANCE, config.duration(), config.resistance());
            grant(player, MobEffects.REGENERATION, config.duration(), config.regeneration());
        }
        // Shared vanilla effects may come from other sources. Never purge them on reload.
        if (!config.enabled() && player.hasEffect(RANGER.get())) player.removeEffect(RANGER.get());
        BuffSpeed.set(player, SPEED, "wok_infantry.mobile_ranger",
                player.hasEffect(RANGER.get()) ? config.speed() : 0);
    }

    private static void grant(ServerPlayer player, MobEffect effect, int duration, int level) {
        if (level > 0) player.addEffect(new MobEffectInstance(effect, duration, level - 1, false, false, false));
    }
}
