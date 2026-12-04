package com.wok.fob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

public final class SurfaceSample {
    public static byte[] read(Level world,LevelChunk chunk) {
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        byte[] colors=new byte[256];
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        var heights=Heightmap.Types.MOTION_BLOCKING;
        int bottom=world.getMinBuildHeight();
        LevelChunk north=world.getChunkSource().getChunkNow(chunk.getPos().x,chunk.getPos().z-1);
        for(int x=x0;x<x0+16;x++){
            int previous=(north==null?chunk:north).getHeight(heights,x,north==null?z0:z0-1);
            for(int z=z0;z<z0+16;z++){
                int h=chunk.getHeight(heights,x,z);
                MapColor color=MapColor.NONE;
                for(int y=h;y>=bottom && y>=h-16 && color==MapColor.NONE;y--){
                    pos.set(x,y,z);
                    var state=chunk.getBlockState(pos);
                    color=state.getMapColor(world,pos);
                    if(!state.getFluidState().isEmpty() && !state.isSolidRender(world,pos))
                        color=state.getFluidState().createLegacyBlock().getMapColor(world,pos);
                }
                var shade=h>previous?MapColor.Brightness.HIGH:h<previous?MapColor.Brightness.LOW:MapColor.Brightness.NORMAL;
                previous=h;
                colors[(z-z0)*16+x-x0]=color==MapColor.NONE?0:color.getPackedId(shade);
            }
        }
        return colors;
    }
}
