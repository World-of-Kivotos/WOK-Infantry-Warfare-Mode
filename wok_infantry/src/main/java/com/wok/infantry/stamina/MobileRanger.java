package com.wok.infantry.stamina;

import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.battle.BattleService;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.integration.downed.DownedStateBridge;
import com.wok.infantry.integration.sbw.SbwVehicleAmmoAdapter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.*;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = WokInfantryMod.MOD_ID)
public final class MobileRanger {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, WokInfantryMod.MOD_ID);
    public static final RegistryObject<MobEffect> RANGER = EFFECTS.register("mobile_ranger",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x99eb70) {}
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED,
                            "8e1d5251-3014-4395-81db-41251cc41f38", 0.12,
                            AttributeModifier.Operation.MULTIPLY_TOTAL));
    private static final int DURATION = 30 * 20;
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
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !pending.remove(player) || player.isPassenger() || !eligible(player)) return;
        // Vanilla effect merging refreshes equal levels without stacking or replacing stronger effects.
        player.addEffect(new MobEffectInstance(RANGER.get(), DURATION, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, DURATION, 0, false, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DURATION, 0, false, false, false));
    }
}
