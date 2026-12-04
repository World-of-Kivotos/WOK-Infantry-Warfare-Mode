package com.wok.fob.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import com.wok.fob.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import java.util.*;

/** Render-thread surface cache. Combines local chunks and server-provided deployment surroundings. */
public final class SurfaceTiles {
    private static final int SIZE=128, LIMIT=64;
    private static final LinkedHashMap<Key,Tile> tiles=new LinkedHashMap<>(64,0.75f,true);
    private static final List<ChunkPos> offsets=new ArrayList<>();
    private record Key(ResourceLocation dimension,int x,int z) {}
    private static ResourceLocation requested;
    private static long refresh;
    private static int cursor,radius;
    private static long nextScan;
    static {
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e)->{
            reset();
        });
    }

    private static final class Tile {
        final ResourceLocation dimension;
        final int x,z;
        final NativeImage pixels=new NativeImage(SIZE,SIZE,true);
        final DynamicTexture texture=new DynamicTexture(pixels);
        final ResourceLocation id=Minecraft.getInstance().getTextureManager().register("wok_surface",texture);
        boolean dirty;
        Tile(ResourceLocation dim,int x,int z){dimension=dim;this.x=x;this.z=z;}
        void close(){Minecraft.getInstance().getTextureManager().release(id);}
    }

    private static void reset() {
        tiles.values().forEach(Tile::close);
        tiles.clear();
        requested=null;refresh=0;cursor=0;nextScan=0;
    }

    public static void pointsChanged(){requested=null;refresh=0;}

    public static void draw(GuiGraphics g,ResourceLocation dim,int l,int t,int r,int b,double cx,double cz,double scale) {
        Minecraft mc=Minecraft.getInstance();

        if(mc.level==null || mc.player==null || mc.getConnection()==null)return;
        long now=System.nanoTime();
        if((!dim.equals(requested) || now>=refresh) && SurfaceSync.CHANNEL.isRemotePresent(mc.getConnection().getConnection())){
            SurfaceSync.CHANNEL.sendToServer(new SurfaceSync.Request(dim));
            requested=dim;refresh=now+6000000000L;
        }
        if(mc.level.dimension().location().equals(dim) && now>=nextScan){
            nextScan=now+25000000L;
            scan(mc.level,mc.player.chunkPosition(),Math.min(24,mc.options.getEffectiveRenderDistance()+1));
        }
        for(Tile tile:tiles.values()){
            if(!tile.dimension.equals(dim))continue;
            int x=(int)Math.round((l+r)*0.5+(tile.x-cx)*scale);
            int y=(int)Math.round((t+b)*0.5+(tile.z-cz)*scale);
            int endX=(int)Math.round((l+r)*0.5+(tile.x+SIZE-cx)*scale);
            int endY=(int)Math.round((t+b)*0.5+(tile.z+SIZE-cz)*scale);
            if(x>=r || y>=b || endX<=l || endY<=t || endX<=x || endY<=y)continue;
            if(tile.dirty){tile.texture.upload();tile.dirty=false;}
            g.blit(tile.id,x,y,endX-x,endY-y,0f,0f,SIZE,SIZE,SIZE,SIZE);
        }
    }

    private static void scan(ClientLevel world,ChunkPos origin,int distance) {
        if(radius!=distance){
            radius=distance;cursor=0;offsets.clear();
            for(int z=-radius;z<=radius;z++)for(int x=-radius;x<=radius;x++)offsets.add(new ChunkPos(x,z));
            offsets.sort(Comparator.comparingInt(p->p.x*p.x+p.z*p.z));
        }
        long until=System.nanoTime()+1800000L;
        for(int i=0;i<12;i++){
            ChunkPos delta=offsets.get(cursor++);
            if(cursor==offsets.size())cursor=0;
            LevelChunk chunk=world.getChunkSource().getChunkNow(origin.x+delta.x,origin.z+delta.z);
            if(chunk!=null)accept(world.dimension().location(),chunk.getPos().x,chunk.getPos().z,SurfaceSample.read(world,chunk));
            if(System.nanoTime()>=until)break;
        }
    }

    public static void accept(ResourceLocation dim,int chunkX,int chunkZ,byte[] colors) {
        int x0=chunkX*16,z0=chunkZ*16;
        int tx=Math.floorDiv(x0,SIZE),tz=Math.floorDiv(z0,SIZE);
        Tile tile=tiles.computeIfAbsent(new Key(dim,tx,tz),k->new Tile(dim,tx*SIZE,tz*SIZE));
        if(tiles.size()>LIMIT)tiles.remove(tiles.keySet().iterator().next()).close();
        for(int i=0;i<256;i++){
            int pixel=colors[i]==0?0:MapColor.getColorFromPackedId(colors[i]&255);
            int u=x0-tile.x+(i&15),v=z0-tile.z+(i>>4);
            if(tile.pixels.getPixelRGBA(u,v)!=pixel){
                tile.pixels.setPixelRGBA(u,v,pixel);
                tile.dirty=true;
            }
        }
    }
}
