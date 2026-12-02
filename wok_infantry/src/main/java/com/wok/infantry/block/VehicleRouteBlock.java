package com.wok.infantry.block;

import com.wok.infantry.formation.VehicleDeploymentType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.wok.infantry.battle.ActionResult;
import com.wok.infantry.battle.BattleRules;
import com.wok.infantry.battle.Faction;
import com.wok.infantry.deployment.VehicleRoutes;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Solid pad with a sturdy top so the shared vehicle provider checks the actual spawn floor. */
public final class VehicleRouteBlock extends Block {
    public static final EnumProperty<DeploymentBeaconMode> MODE = VehicleDeploymentBlock.MODE;
    public static final DirectionProperty FACING = VehicleDeploymentBlock.FACING;

    private final VehicleDeploymentType type;

    public VehicleRouteBlock(Properties props) {
        this(props, VehicleDeploymentType.LEGACY);
    }

    public VehicleRouteBlock(Properties props, VehicleDeploymentType type) {
        super(props);
        this.type = java.util.Objects.requireNonNull(type);
        registerDefaultState(stateDefinition.any().setValue(MODE, DeploymentBeaconMode.UNBOUND)
                .setValue(FACING, Direction.NORTH));
    }

    public VehicleDeploymentType type() {
        return type;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE, FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel world)) return InteractionResult.SUCCESS;
        VehicleRoutes data = VehicleRoutes.get(world);
        var route = data.at(pos);
        var held = player.getItemInHand(hand);
        Faction side = held.is(Items.BLUE_DYE) ? Faction.BLUE : held.is(Items.RED_DYE) ? Faction.RED : null;
        String message;
        if (side == null && !held.is(Items.NAME_TAG) && !held.is(Items.COMPASS)) {
            message = route == null ? type.displayName() + "路线尚未绑定，用蓝色或红色染料指定阵营"
                    : type.displayName() + " · " + route.side().id() + " · " + route.name() + " · " + Math.round(route.yaw()) + "°";
        } else if (!player.hasPermissions(BattleRules.ADMIN_PERMISSION_LEVEL)) {
            message = "只有管理员可以配置载具增援路线";
        } else if (side != null) {
            message = data.configure(world, pos, side, route != null && route.side() == side ? route.name() : null,
                    route == null ? state.getValue(FACING).toYRot() : route.yaw()).message();
        } else if (route == null) {
            message = "请先用蓝色或红色染料指定阵营";
        } else if (held.is(Items.NAME_TAG) && !held.hasCustomHoverName()) {
            message = "请先在铁砧上为命名牌命名";
        } else {
            message = data.configure(world, pos, route.side(),
                    held.is(Items.NAME_TAG) ? held.getHoverName().getString() : route.name(),
                    held.is(Items.COMPASS) ? player.getYRot() : route.yaw()).message();
        }
        player.sendSystemMessage(Component.literal(message));
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel world) VehicleRoutes.get(world).remove(pos);
        super.onRemove(state, level, pos, next, moved);
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("route").requires(src -> src.hasPermission(BattleRules.ADMIN_PERMISSION_LEVEL));
        for (Faction side : Faction.values()) {
            root.then(Commands.literal(side.id()).then(Commands.argument("pad", BlockPosArgument.blockPos())
                    .then(Commands.argument("target", BlockPosArgument.blockPos())
                    .then(Commands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                        var src = ctx.getSource();
                        var pad = BlockPosArgument.getLoadedBlockPos(ctx, "pad");
                        var target = BlockPosArgument.getBlockPos(ctx, "target");
                        int dx = target.getX() - pad.getX(), dz = target.getZ() - pad.getZ();
                        if (dx == 0 && dz == 0) {
                            src.sendFailure(Component.literal("朝向目标须与出生方块的水平位置不同"));
                            return 0;
                        }
                        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                        ActionResult result = VehicleRoutes.get(src.getLevel()).configure(src.getLevel(),
                                pad, side, StringArgumentType.getString(ctx, "name"), yaw);
                        if (!result.success()) src.sendFailure(Component.literal(result.message()));
                        else src.sendSuccess(() -> Component.literal(result.message()), false);
                        return result.success() ? 1 : 0;
                    })))));
        }
        dispatcher.register(Commands.literal("battle").then(root));
    }
}
