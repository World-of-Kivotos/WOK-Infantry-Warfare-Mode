package com.wok.fob;

import com.wok.fob.client.SurfaceTiles;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;

/** A waiting player can be in a different dimension. Only the server chooses sample coordinates. */
public final class SurfaceSync {
    public static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath("wok_fob","surface"),()->"1",
            NetworkRegistry.acceptMissingOr("1"),NetworkRegistry.acceptMissingOr("1"));
    public record Request(ResourceLocation dimension) {}
    private record Key(ResourceLocation dimension,int x,int z) {}
    private record Patch(Key key,byte[] colors) {
        void write(FriendlyByteBuf b){
            b.writeResourceLocation(key.dimension);b.writeInt(key.x);b.writeInt(key.z);b.writeBytes(colors);
        }
        static Patch read(FriendlyByteBuf b){
            Key key=new Key(b.readResourceLocation(),b.readInt(),b.readInt());
            byte[] colors=new byte[256];b.readBytes(colors);
            return new Patch(key,colors);
        }
    }
    private record Cached(int tick,Patch patch) {}
    private record Job(ResourceLocation dimension,Deque<ChunkPos> pending) {}
    private final Map<ServerPlayer,Integer> last=new WeakHashMap<>();
    private final LinkedHashMap<ServerPlayer,Job> jobs=new LinkedHashMap<>();
    private final LinkedHashMap<Key,Cached> cache=new LinkedHashMap<>();
    private static final int RANGE=4;

    public SurfaceSync(){
        CHANNEL.messageBuilder(Request.class,0,NetworkDirection.PLAY_TO_SERVER)
                .encoder((m,b)->b.writeResourceLocation(m.dimension)).decoder(b->new Request(b.readResourceLocation()))
                .consumerMainThread((m,c)->request(c.get().getSender(),m.dimension)).add();
        CHANNEL.messageBuilder(Patch.class,1,NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Patch::write).decoder(Patch::read)
                .consumerMainThread((m,c)->SurfaceTiles.accept(m.key.dimension,m.key.x,m.key.z,m.colors)).add();
    }

    private List<ChunkPos> centers(ServerPlayer p,ResourceLocation dim){
        return DeploymentService.get(p).stream().flatMap(d->d.pointsFor(p).stream())
                .filter(point->point.dimension().equals(dim)).map(point->new ChunkPos(point.position())).distinct().toList();
    }

    private void request(ServerPlayer p,ResourceLocation dim){
        if(p==null)return;
        int now=p.serverLevel().getServer().getTickCount();
        if(now-last.getOrDefault(p,-100)<20)return;
        last.put(p,now);
        var centers=centers(p,dim);
        Set<ChunkPos> queue=new LinkedHashSet<>();
        outer:for(int r=0;r<=RANGE;r++)for(var center:centers)
            for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(Math.max(Math.abs(x),Math.abs(z))==r){
                queue.add(new ChunkPos(center.x+x,center.z+z));
                if(queue.size()>=1024)break outer;
            }
        jobs.put(p,new Job(dim,new ArrayDeque<>(queue)));
    }

    @SubscribeEvent public void stop(ServerStoppedEvent event){jobs.clear();last.clear();cache.clear();}

    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e){
        if(e.phase!=TickEvent.Phase.END || jobs.isEmpty())return;
        var server=e.getServer();
        int now=server.getTickCount();
        long deadline=System.nanoTime()+1500000L;
        int budget=24;
        while(budget>0 && !jobs.isEmpty() && System.nanoTime()<deadline){
            ServerPlayer p=jobs.keySet().iterator().next();
            Job job=jobs.remove(p);
            if(server.getPlayerList().getPlayer(p.getUUID())!=p)continue;
            var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,job.dimension));
            if(level==null)continue;
            var visible=centers(p,job.dimension);
            if(visible.isEmpty())continue;
            for(int i=0;i<8 && budget>0 && !job.pending.isEmpty();i++,budget--){
                ChunkPos pos=job.pending.remove();
                if(visible.stream().noneMatch(c->Math.abs(c.x-pos.x)<=RANGE && Math.abs(c.z-pos.z)<=RANGE))continue;
                Key key=new Key(job.dimension,pos.x,pos.z);
                Cached entry=cache.get(key);
                if(entry==null || now-entry.tick>=60){
                    var chunk=level.getChunkSource().getChunkNow(pos.x,pos.z);
                    if(chunk==null)continue;
                    entry=new Cached(now,new Patch(key,SurfaceSample.read(level,chunk)));
                    cache.put(key,entry);
                    if(cache.size()>2048)cache.remove(cache.keySet().iterator().next());
                }
                CHANNEL.send(PacketDistributor.PLAYER.with(()->p),entry.patch);
                if(System.nanoTime()>=deadline){budget=0;break;}
            }
            if(!job.pending.isEmpty())jobs.put(p,job);
        }
    }
}
