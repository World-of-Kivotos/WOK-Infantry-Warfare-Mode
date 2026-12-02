package com.wok.infantry.integration.tacz;

import com.wok.infantry.WokInfantryMod;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

/** Reads the authoritative TaCZ Bipod state after its deploy animation has completed. */
public final class TaczBipodSupport {
    private static final Access ACCESS = resolve();
    private static boolean failureLogged;

    private TaczBipodSupport() {
    }

    public static boolean isDeployed(ServerPlayer player) {
        if (ACCESS == null) {
            return false;
        }
        try {
            Object type = ACCESS.settledType().invoke(null, player);
            // TaCZ Bipod also supports leaning an ordinary gun against a corner.
            return type != null && (boolean) ACCESS.hasBipod().invoke(null, player,
                    ACCESS.fromServerConfig().invoke(null));
        } catch (ReflectiveOperationException | LinkageError exception) {
            if (!failureLogged) {
                WokInfantryMod.LOGGER.warn("Cannot read the TaCZ Bipod deployment state", exception);
                failureLogged = true;
            }
            return false;
        }
    }

    private static Access resolve() {
        if (!ModList.get().isLoaded("taczbipod")) {
            return null;
        }
        try {
            Class<?> manager = Class.forName("net.taczbipod.server.ServerBraceManager");
            Class<?> rules = Class.forName("net.taczbipod.BraceRules");
            Class<?> logic = Class.forName("net.taczbipod.BraceLogic");
            return new Access(manager.getMethod("settledType", ServerPlayer.class),
                    rules.getMethod("fromServerConfig"), logic.getMethod("hasBipod", Player.class, rules));
        } catch (ReflectiveOperationException | LinkageError exception) {
            WokInfantryMod.LOGGER.warn("TaCZ Bipod stamina integration is unavailable", exception);
            return null;
        }
    }

    private record Access(Method settledType, Method fromServerConfig, Method hasBipod) {
    }
}
