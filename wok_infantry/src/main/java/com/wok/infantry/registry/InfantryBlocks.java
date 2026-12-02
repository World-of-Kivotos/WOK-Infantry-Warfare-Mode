package com.wok.infantry.registry;

import com.wok.infantry.formation.VehicleDeploymentType;
import java.util.EnumMap;
import java.util.Map;
import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.block.DeploymentBeaconBlock;
import com.wok.infantry.block.AmmoSupplyCrateBlock;
import com.wok.infantry.block.LargeAmmoSupplyStationBlock;
import com.wok.infantry.block.MediumAmmoSupplyCrateBlock;
import com.wok.infantry.block.RallyRadioBlock;
import com.wok.infantry.block.VehicleDeploymentBlock;
import com.wok.infantry.block.VehicleRouteBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class InfantryBlocks {
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, WokInfantryMod.MOD_ID);

    public static final RegistryObject<Block> DEPLOYMENT_BEACON = BLOCKS.register(
             "deployment_beacon",
             () -> new DeploymentBeaconBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                     .strength(4.0F, 3_600_000.0F)
                     .pushReaction(PushReaction.BLOCK)));

    private static final Map<VehicleDeploymentType, RegistryObject<Block>> DEPLOYMENTS =
            new EnumMap<>(VehicleDeploymentType.class);
    private static final Map<VehicleDeploymentType, RegistryObject<Block>> ROUTES =
            new EnumMap<>(VehicleDeploymentType.class);

    static {
        for (VehicleDeploymentType type : VehicleDeploymentType.values()) {
            String suffix = type == VehicleDeploymentType.LEGACY ? "" : "_" + type.id();
            DEPLOYMENTS.put(type, BLOCKS.register("vehicle_deployment" + suffix,
                    () -> new VehicleDeploymentBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                            .strength(4.0F, 3_600_000.0F).noOcclusion().pushReaction(PushReaction.BLOCK), type)));
            ROUTES.put(type, BLOCKS.register("vehicle_route" + suffix,
                    () -> new VehicleRouteBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                            .strength(4.0F, 3_600_000.0F).pushReaction(PushReaction.BLOCK), type)));
        }
    }

    public static final RegistryObject<Block> VEHICLE_DEPLOYMENT = vehicleDeployment(VehicleDeploymentType.LEGACY);
    public static final RegistryObject<Block> VEHICLE_ROUTE = vehicleRoute(VehicleDeploymentType.LEGACY);

    public static RegistryObject<Block> vehicleDeployment(VehicleDeploymentType type) {
        return DEPLOYMENTS.get(type);
    }

    public static RegistryObject<Block> vehicleRoute(VehicleDeploymentType type) {
        return ROUTES.get(type);
    }

    public static final RegistryObject<Block> AMMO_SUPPLY_CRATE = BLOCKS.register(
            "ammo_supply_crate",
            () -> new AmmoSupplyCrateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 3_600_000.0F)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> MEDIUM_AMMO_SUPPLY_CRATE = BLOCKS.register(
            "medium_ammo_supply_crate",
            () -> new MediumAmmoSupplyCrateBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(4.0F, 3_600_000.0F)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> LARGE_AMMO_SUPPLY_STATION = BLOCKS.register(
            "large_ammo_supply_station",
            () -> new LargeAmmoSupplyStationBlock(
                    BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                            .strength(4.0F, 3_600_000.0F)
                            .noOcclusion()
                            .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> RALLY_RADIO = BLOCKS.register(
            "rally_radio",
            () -> new RallyRadioBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK)
                    .strength(-1.0F, 3_600_000.0F)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    private InfantryBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
