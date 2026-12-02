package com.wok.infantry.registry;

import com.wok.infantry.formation.VehicleDeploymentType;
import java.util.EnumMap;
import java.util.Map;
import com.wok.infantry.WokInfantryMod;
import com.wok.infantry.battle.BattleRules;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class InfantryItems {
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, WokInfantryMod.MOD_ID);

    public static final RegistryObject<Item> DEPLOYMENT_BEACON = ITEMS.register(
            "deployment_beacon",
            () -> new OperatorBlockItem(InfantryBlocks.DEPLOYMENT_BEACON.get(),
                    new Item.Properties(),
                    "message.wok_infantry.deployment_beacon.place_denied",
                    "message.wok_infantry.deployment_beacon.internal_denied"));

    private static final Map<VehicleDeploymentType, RegistryObject<Item>> DEPLOYMENTS =
            new EnumMap<>(VehicleDeploymentType.class);
    private static final Map<VehicleDeploymentType, RegistryObject<Item>> ROUTES =
            new EnumMap<>(VehicleDeploymentType.class);

    static {
        for (VehicleDeploymentType type : VehicleDeploymentType.values()) {
            DEPLOYMENTS.put(type, registerVehicleItem(InfantryBlocks.vehicleDeployment(type)));
            ROUTES.put(type, registerVehicleItem(InfantryBlocks.vehicleRoute(type)));
        }
    }

    private static RegistryObject<Item> registerVehicleItem(RegistryObject<Block> block) {
        return ITEMS.register(block.getId().getPath(), () -> new OperatorBlockItem(block.get(),
                new Item.Properties(), "message.wok_infantry.vehicle_deployment.place_denied",
                "message.wok_infantry.vehicle_deployment.internal_denied"));
    }

    public static final RegistryObject<Item> VEHICLE_DEPLOYMENT = vehicleDeployment(VehicleDeploymentType.LEGACY);
    public static final RegistryObject<Item> VEHICLE_ROUTE = vehicleRoute(VehicleDeploymentType.LEGACY);

    public static RegistryObject<Item> vehicleDeployment(VehicleDeploymentType type) {
        return DEPLOYMENTS.get(type);
    }

    public static RegistryObject<Item> vehicleRoute(VehicleDeploymentType type) {
        return ROUTES.get(type);
    }

    public static final RegistryObject<Item> AMMO_SUPPLY_CRATE = ITEMS.register(
            "ammo_supply_crate",
            () -> new BlockItem(InfantryBlocks.AMMO_SUPPLY_CRATE.get(),
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> MEDIUM_AMMO_SUPPLY_CRATE = ITEMS.register(
            "medium_ammo_supply_crate",
            () -> new BlockItem(InfantryBlocks.MEDIUM_AMMO_SUPPLY_CRATE.get(),
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> LARGE_AMMO_SUPPLY_STATION = ITEMS.register(
            "large_ammo_supply_station",
            () -> new BlockItem(InfantryBlocks.LARGE_AMMO_SUPPLY_STATION.get(),
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> RALLY_RADIO = ITEMS.register(
            "rally_radio",
            () -> new BlockItem(InfantryBlocks.RALLY_RADIO.get(),
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> BASE_SUPPLY_TOOL = ITEMS.register(
            "base_supply_tool", () -> new Item(new Item.Properties().stacksTo(1)));

    private InfantryItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /** Block item whose placement is reserved for permission-level-2 administrators. */
    private static final class OperatorBlockItem extends BlockItem {
        private final String placeDeniedKey;
        private final String internalDeniedKey;

        private OperatorBlockItem(Block block, Properties properties,
                                  String placeDeniedKey, String internalDeniedKey) {
            super(block, properties);
            this.placeDeniedKey = placeDeniedKey;
            this.internalDeniedKey = internalDeniedKey;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (!context.getLevel().isClientSide) {
                if (!(context.getPlayer() instanceof ServerPlayer player)
                        || !player.hasPermissions(BattleRules.ADMIN_PERMISSION_LEVEL)) {
                    if (context.getPlayer() != null) {
                        context.getPlayer().sendSystemMessage(Component.translatable(
                                placeDeniedKey));
                    }
                    return InteractionResult.FAIL;
                }
                if (player.serverLevel().dimension().equals(DeploymentService.HOLDING_LEVEL)
                        || player.serverLevel().dimension().equals(
                        DeploymentService.LOBBY_LEVEL)) {
                    player.sendSystemMessage(Component.translatable(
                            internalDeniedKey));
                    return InteractionResult.FAIL;
                }
            }
            return super.useOn(context);
        }
    }
}
