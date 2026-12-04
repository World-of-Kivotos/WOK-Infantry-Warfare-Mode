package com.wok.fob;

import com.wok.fob.client.StationNames;
import com.wok.infantry.deployment.DeploymentPointKind;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;

/** Only annotate points already visible to the recipient. Never transmit enemy sites or construction sites. */
public final class StationSync {
    private final SimpleChannel channel=NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath("wok_fob","names"),()->"1",
            NetworkRegistry.acceptMissingOr("1"),NetworkRegistry.acceptMissingOr("1"));
    private final Map<ServerPlayer,Names> sent=new WeakHashMap<>();

    public StationSync() {
        channel.messageBuilder(Names.class,0,NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Names::write).decoder(Names::read)
                .consumerMainThread((msg,ctx)->StationNames.update(msg.values())).add();
    }

    record Names(Map<UUID,Integer> values) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(values.size());
            values.forEach((id,n)->{buf.writeUUID(id);buf.writeVarInt(n);});
        }
        static Names read(FriendlyByteBuf buf) {
            int count=buf.readVarInt();
            if(count<0 || count>4096) throw new IllegalArgumentException("Invalid FOB count");
            Map<UUID,Integer> values=new HashMap<>();
            for(int i=0;i<count;i++) {
                UUID id=buf.readUUID();
                int n=buf.readVarInt();
                if(n>0) values.put(id,n);
            }
            return new Names(Map.copyOf(values));
        }
    }

    public static int number(ServerPlayer player,UUID id) {
        if(id==null)return 0;
        var ledger=Sites.get(player.serverLevel().getServer());
        ledger.numberCompleted();
        return DeploymentService.get(player).stream().flatMap(d->d.pointsFor(player).stream())
                .filter(p->p.id().equals(id)).mapToInt(p->number(ledger,p)).findFirst().orElse(0);
    }

    private static int number(Sites ledger,com.wok.infantry.deployment.DeploymentPoint point) {
        if(point.kind()!=DeploymentPointKind.FIELD_BEACON)return 0;
        for(var site:ledger.sites) {
            if(!site.complete || !site.side.equals(point.faction().id())
                    || !site.dimension.location().equals(point.dimension()))continue;
            // Both templates reserve two clear blocks above the central floor beacon.
            // Migrate by this exact feet position once, then follow the persistent deployment ID.
            if(site.pointId==null && site.center.above().equals(point.position())) {
                site.pointId=point.id();
                ledger.setDirty();
            }
            if(point.id().equals(site.pointId))return site.number;
        }
        return 0;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        var server=event.getServer();
        if(event.phase!=TickEvent.Phase.END || server.getTickCount()%10!=0) return;
        var deployment=DeploymentService.get(server).orElse(null);
        if(deployment==null) return;
        var ledger=Sites.get(server);
        ledger.numberCompleted();
        for(var player:server.getPlayerList().getPlayers()) {
            if(!channel.isRemotePresent(player.connection.connection)) continue;
            Map<UUID,Integer> visible=new HashMap<>();
            if(!ledger.sites.isEmpty()) for(var point:deployment.pointsFor(player)) {
                int n=number(ledger,point);
                if(n>0) visible.put(point.id(),n);
            }
            Names next=new Names(Map.copyOf(visible));
            if(!next.equals(sent.get(player))) {
                channel.send(PacketDistributor.PLAYER.with(()->player),next);
                sent.put(player,next);
            }
        }
    }
}
