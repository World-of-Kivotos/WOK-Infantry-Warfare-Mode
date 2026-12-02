package com.wok.infantry.mixin;

import com.wok.infantry.integration.mantle.TacticalMantleGate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tactical Mantle 1.0.2 starts the climb in the two-argument overload, 1.0.4 in the three-argument one. */
@Pseudo
@Mixin(targets = "com.codex.tacticalmantle.server.MantleServer", remap = false)
public abstract class TacticalMantleServerMixin {
    private static final String LEGACY_START = "tryStartMantle(Lnet/minecraft/server/level/ServerPlayer;"
            + "Lnet/minecraft/core/BlockPos;)V";
    private static final String START = "tryStartMantle(Lnet/minecraft/server/level/ServerPlayer;"
            + "Lnet/minecraft/core/BlockPos;Z)V";

    @Inject(method = LEGACY_START, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void wokInfantry$gateLegacy(ServerPlayer player, BlockPos pos, CallbackInfo ci) {
        if (!TacticalMantleGate.allows(player)) {
            ci.cancel();
        }
    }

    @Inject(method = START, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void wokInfantry$gateMantle(ServerPlayer player, BlockPos pos, boolean airborne,
                                               CallbackInfo ci) {
        if (!TacticalMantleGate.allows(player)) {
            ci.cancel();
        }
    }

    @Inject(method = LEGACY_START, at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/network/simple/SimpleChannel;send("
                    + "Lnet/minecraftforge/network/PacketDistributor$PacketTarget;"
                    + "Ljava/lang/Object;)V"), require = 0, remap = false)
    private static void wokInfantry$chargeLegacy(ServerPlayer player, BlockPos pos, CallbackInfo ci) {
        TacticalMantleGate.started(player);
    }

    @Inject(method = START, at = @At(value = "INVOKE",
            target = "Lcom/codex/tacticalmantle/server/MantleServer;sendPhase("
                    + "Lnet/minecraft/server/level/ServerPlayer;"
                    + "Lcom/codex/tacticalmantle/server/MantleServer$MantleState;I)V"),
            require = 0, remap = false)
    private static void wokInfantry$chargeMantle(ServerPlayer player, BlockPos pos, boolean airborne,
                                                 CallbackInfo ci) {
        TacticalMantleGate.started(player);
    }
}
