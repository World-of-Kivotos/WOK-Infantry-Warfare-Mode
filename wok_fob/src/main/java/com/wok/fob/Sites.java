package com.wok.fob;

import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import java.io.IOException;
import java.util.*;

// One ledger across dimensions so an unfinished build reserves a formation slot immediately.
final class Sites extends SavedData {
    final List<Site> sites = new ArrayList<>();
    static Sites get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Sites::load,Sites::new,"wok_fob_sites");
    }
    static final class Site {
        final ResourceKey<Level> dimension;
        final BlockPos center;
        final Direction forward;
        final UUID owner;
        final String side, formation;
        int ticks, number;
        UUID pointId;
        boolean complete;
        transient Blueprint plan;
        transient String lastNotice = "";

        Site(ResourceKey<Level> dim, BlockPos pos, Direction dir, UUID owner, String side, String formation) {
            this.dimension=dim; this.center=pos.immutable(); this.forward=dir;
            this.owner=owner; this.side=side; this.formation=formation;
        }
        Blueprint plan(ServerLevel level) throws IOException {
            if (plan==null) plan=Blueprint.read(level,center,forward,side);
            return plan;
        }
        boolean matches(Access a) {
            return a!=null && side.equals(a.side().id()) && formation.equals(a.formation());
        }
        CompoundTag save() {
            var n=new CompoundTag();
            n.putString("dimension",dimension.location().toString());
            n.putLong("center",center.asLong());
            n.putString("direction",forward.getName());
            n.putUUID("owner",owner);
            n.putString("side",side); n.putString("formation",formation);
            if (number>0) n.putInt("number",number);
            if (pointId!=null) n.putUUID("pointId",pointId);
            n.putInt("ticks",ticks); n.putBoolean("complete",complete);
            return n;
        }
        static Site load(CompoundTag n) {
            var dim=ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(n.getString("dimension")));
            var site=new Site(dim,BlockPos.of(n.getLong("center")),Direction.byName(n.getString("direction")),
                    n.getUUID("owner"),n.getString("side"),n.getString("formation"));
            site.number=n.getInt("number");
            if (n.hasUUID("pointId")) site.pointId=n.getUUID("pointId");
            site.ticks=n.getInt("ticks"); site.complete=n.getBoolean("complete");
            return site;
        }
    }
    // Reserve all surviving numbers before filling holes, including when migrating old saves.
    void numberCompleted() {
        Map<String,Set<Integer>> used=new HashMap<>();
        for (Site s:sites) if (s.complete && s.number>0
                && !used.computeIfAbsent(s.side,k->new HashSet<>()).add(s.number)) s.number=0;
        for (Site s:sites) if (s.complete && s.number<=0) {
            var taken=used.computeIfAbsent(s.side,k->new HashSet<>());
            s.number=Rules.firstFree(taken);
            taken.add(s.number);
            setDirty();
        }
    }
    void prune(MinecraftServer server) {
        var deployment=DeploymentService.get(server).orElse(null);
        if (deployment==null) return;
        if (sites.removeIf(s -> {
            if (!s.complete) return false;
            var l=server.getLevel(s.dimension);
            return l!=null && l.hasChunkAt(s.center) && deployment.beaconFactionAt(l,s.center)
                    .map(f -> !f.id().equals(s.side)).orElse(true);
        })) setDirty();
    }
    static Sites load(CompoundTag n) {
        var ledger=new Sites();
        for(Tag t:n.getList("sites",Tag.TAG_COMPOUND)) ledger.sites.add(Site.load((CompoundTag)t));
        return ledger;
    }
    public CompoundTag save(CompoundTag n) {
        var list=new ListTag();
        for(var s:sites) list.add(s.save());
        n.put("sites",list);
        return n;
    }
}
