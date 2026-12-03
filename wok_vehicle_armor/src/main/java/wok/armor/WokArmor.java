package wok.armor;

import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import wok.armor.hud.RepairHudNetwork;
import wok.armor.hud.RepairHudServer;
import wok.armor.sound.ComponentBreakNetwork;

@Mod(WokArmor.ID)
public final class WokArmor {
    public static final String ID = "wok_vehicle_armor";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    public WokArmor() {
        if (ModList.get().isLoaded("civilized_sbw"))
            throw new IllegalStateException("WOK Vehicle Armor replaces sbw-dmg-tweak (civilized_sbw). Install only one of these armor mods.");
        RepairHudNetwork.register();
        ComponentBreakNetwork.register();
        ArmorSettingsNetwork.register();
        VehicleStateNetwork.register();
        MinecraftForge.EVENT_BUS.addListener(ArmorData::register);
        MinecraftForge.EVENT_BUS.addListener(ArmorSettingsNetwork::sync);
        MinecraftForge.EVENT_BUS.addListener(VehicleStateNetwork::sync);
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener(RepairHudServer::endTick);
    }
    static Profiles profiles(MinecraftServer server) {
        ArmorData.Snapshot active = ArmorData.active(server);
        return active == null ? null : active.profiles();
    }
    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.m_82127_("wok_sbwarmor")
            .requires(s -> s.m_6761_(2))
            .then(Commands.m_82127_("reload").executes(ctx -> event.getDispatcher().execute("reload", ctx.getSource())))
            .then(Commands.m_82127_("status").executes(ctx -> {
                ArmorData.Snapshot active = ArmorData.active(ctx.getSource().m_81377_());
                if (active == null) {
                    ctx.getSource().m_81352_(Component.m_237113_("WOK armor: armor data are not loaded."));
                    return 0;
                }
                Profiles p = active.profiles();
                ctx.getSource().m_288197_(() -> Component.m_237113_("WOK armor: enabled=" + p.enabled
                    + ", vehicles=" + p.vehicles.size() + ", TaCZ guns=" + p.taczGuns.size()
                    + ", TaCZ ammo=" + p.taczAmmo.size() + ", SBW combinations=" + p.sbwRuleCount()
                    + ", debug=" + p.debug + ", files per source=" + active.sources()), false);
                return Command.SINGLE_SUCCESS;
            })));
    }
}
