package com.wok.fob;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;
import java.io.IOException;
import java.util.*;

record Blueprint(List<Piece> pieces, Map<BlockPos,Integer> indices, BlockPos min, BlockPos max) {
    record Piece(BlockPos pos, BlockState state, CompoundTag data) {}
    AABB area() { return new AABB(min, max.offset(1,1,1)); }

    static Blueprint read(ServerLevel level, BlockPos center, Direction forward, String side) throws IOException {
        var path = ResourceLocation.fromNamespaceAndPath("wok_infantry", "structures/fob/" + Rules.template(side) + ".nbt");
        CompoundTag root;
        try (var stream = level.getServer().getResourceManager().open(path)) {
            root = NbtIo.readCompressed(stream);
        }
        Rotation rot = switch (forward) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IOException("方向无效");
        };
        var registry = level.registryAccess().registryOrThrow(Registries.BLOCK).asLookup();
        List<BlockState> palette = new ArrayList<>();
        for (Tag t : root.getList("palette", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag)t;
            var name = ResourceLocation.parse(entry.getString("Name"));
            if (!ForgeRegistries.BLOCKS.containsKey(name)) throw new IOException("缺少方块 " + name);
            palette.add(NbtUtils.readBlockState(registry, entry).rotate(rot));
        }
        var pieces = new ArrayList<Piece>();
        int rx = forward.getAxis() == Direction.Axis.Z ? 4 : 6;
        int rz = 10 - rx;
        var min = center.offset(-rx,0,-rz);
        var max = center.offset(rx,5,rz);
        for (Tag t : root.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag b = (CompoundTag)t;
            BlockState state = palette.get(b.getInt("state"));
            if (state.isAir()) continue;
            var xyz = b.getList("pos", Tag.TAG_INT);
            int x = xyz.getInt(0), y = xyz.getInt(1), z = xyz.getInt(2);
            if (x<0 || x>=7 || y<0 || y>=6 || z<0 || z>=11) throw new IOException("模板超出施工范围");
            var pos = center.offset(new BlockPos(x-3,y,z-5).rotate(rot));
            if (pos.equals(center)) continue; // Reserve the central floor tile for the final beacon.
            pieces.add(new Piece(pos,state,b.contains("nbt") ? b.getCompound("nbt") : null));
        }
        if (pieces.isEmpty() || pieces.size() >= Rules.TICKS) throw new IOException("模板方块数量异常");
        pieces.sort(Comparator.comparingInt(p -> p.pos().getY()));
        var beacon = ForgeRegistries.BLOCKS.getValue(ResourceLocation.fromNamespaceAndPath("wok_infantry","deployment_beacon"));
        if (beacon == null || beacon.defaultBlockState().isAir()) throw new IOException("缺少部署信标");
        pieces.add(new Piece(center,beacon.defaultBlockState(),null));
        var index = new HashMap<BlockPos,Integer>();
        for (int i=0; i<pieces.size(); i++)
            if (index.put(pieces.get(i).pos(),i)!=null) throw new IOException("模板坐标重复");
        return new Blueprint(List.copyOf(pieces),Map.copyOf(index),min,max);
    }
}
