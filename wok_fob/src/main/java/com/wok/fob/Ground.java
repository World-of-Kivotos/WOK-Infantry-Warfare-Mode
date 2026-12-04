package com.wok.fob;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

final class Ground {
    static String check(ServerLevel l, ServerPlayer p, Blueprint plan, int built) {
        var min=plan.min();
        var max=plan.max();
        if (l.isOutsideBuildHeight(min.below()) || l.isOutsideBuildHeight(max)
                || !l.getWorldBorder().isWithinBounds(min) || !l.getWorldBorder().isWithinBounds(max))
            return "超出世界边界或建筑高度";
        if (!l.hasChunksAt(min,max)) return "场地所在区块尚未加载";
        for (var pos:BlockPos.betweenClosed(min.below(),max)) {
            var state=l.getBlockState(pos);
            if (pos.getY()<min.getY()) {
                if (!state.getFluidState().isEmpty() || !state.isFaceSturdy(l,pos,Direction.UP)
                        || state.getCollisionShape(l,pos).max(Direction.Axis.Y)!=1.0)
                    return "需要连续、等高的实地，检查 "+pos.toShortString();
                continue;
            }
            Integer index=plan.indices().get(pos);
            if (index!=null && index<built) {
                if (!state.is(plan.pieces().get(index).state().getBlock()))
                    return "已建部分受损，请恢复 "+pos.toShortString();
            } else if (!state.isAir() || !state.getFluidState().isEmpty()) {
                return "场地或外围有遮挡，检查 "+pos.toShortString();
            }
            if (index!=null && !l.mayInteract(p,pos)) return "此处禁止施工";
        }
        return null;
    }

    static boolean occupied(ServerLevel level, BlockPos pos) {
        return !level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(pos), e -> !e.isSpectator() && e.isAlive()
                && (e instanceof LivingEntity || e.isPickable())).isEmpty();
    }

    static String place(ServerLevel level, ServerPlayer owner, Blueprint.Piece piece) {
        var pos=piece.pos();
        if (!level.getBlockState(pos).isAir() || !level.mayInteract(owner,pos)) return "目标位置被占用或受保护";
        if (occupied(level,pos)) return "请离开即将放置方块的位置 "+pos.toShortString();
        var snapshot=BlockSnapshot.create(level.dimension(),level,pos);
        if (!level.setBlock(pos,piece.state(),Block.UPDATE_ALL)) return "方块放置失败";
        boolean keep=false;
        try {
            // Automated structure placement. The core forbids ordinary manual block placement.
            // Check the builder through mayInteract above and publish the Forge structure placement without a player.
            if (ForgeEventFactory.onBlockPlace(null,snapshot,Direction.UP)) return "此处禁止施工";
            if (piece.data()!=null) {
                var entity=level.getBlockEntity(pos);
                if (entity==null) return "缺少模板方块实体";
                var data=piece.data().copy();
                data.putInt("x",pos.getX()); data.putInt("y",pos.getY()); data.putInt("z",pos.getZ());
                entity.load(data);
                entity.setChanged();
                level.sendBlockUpdated(pos,piece.state(),piece.state(),Block.UPDATE_CLIENTS);
            }
            keep=level.getBlockState(pos).is(piece.state().getBlock());
            return keep ? null : "方块未能稳定放置";
        } finally {
            if (!keep && level.getBlockState(pos).is(piece.state().getBlock())) snapshot.restore(true,true);
        }
    }
}
