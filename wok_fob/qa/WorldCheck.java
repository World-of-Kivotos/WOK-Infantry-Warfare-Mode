package com.wok.fob;

import com.wok.infantry.battle.Faction;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// Included only with -I qa/test.init.gradle, in a disposable client instance.
@Mod.EventBusSubscriber(modid="wok_fob",value=Dist.CLIENT)
public class WorldCheck {
    static boolean started; static volatile boolean done;
    static int time;
    static final Sites.Site[] sites=new Sites.Site[2];
    static final Sites ledger=new Sites();
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(done){mc.stop();return;}
        if(!started && mc.screen!=null && mc.getOverlay()==null && ++time>=45){
            started=true;time=0;
            mc.createWorldOpenFlows().createFreshLevel("FobQA"+System.currentTimeMillis(),
              new LevelSettings("FOB QA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
              new WorldOptions(12L,false,false),r->r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
        }
    }
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        if(!started||done||e.phase!=TickEvent.Phase.END||e.getServer().getPlayerList().getPlayers().isEmpty())return;
        try {
            var server=e.getServer();var l=server.overworld();var p=server.getPlayerList().getPlayers().get(0);
            var dep=DeploymentService.get(server).orElseThrow();
            if(++time<50)return;
            if(java.nio.file.Files.exists(java.nio.file.Path.of("interaction.test"))){InteractionCheck.run(time,l,p);return;}
            if(time==50){
                dep.setVehicleTestMode(server.createCommandSourceStack(),p,true);
                p.teleportTo(l,0,90,0,0,0);
            }
            if(time<70)return;
            for(int i=0;i<2;i++){
                var side=i==0?Faction.BLUE:Faction.RED;
                var a=new Access(side,"test",2,true,true);
                if(time==70){
                    var s=sites[i]=new Sites.Site(l.dimension(),new BlockPos(i==0?12:-12,90,0),
                            i==0?Direction.SOUTH:Direction.EAST,p.getUUID(),side.id(),"test");
                    var plan=s.plan(l);
                    check(plan.pieces().size()==239,"piece count");
                    for(var pos:BlockPos.betweenClosed(plan.min().below(),plan.max().below(6)))l.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
                    check(Ground.check(l,p,plan,0)==null,"flat "+Ground.check(l,p,plan,0));
                    l.removeBlock(s.center.below(),false);
                    check(Ground.check(l,p,plan,0)!=null,"hole accepted");
                    l.setBlockAndUpdate(s.center.below(),Blocks.STONE.defaultBlockState());
                    l.setBlockAndUpdate(plan.max(),Blocks.GLASS.defaultBlockState());
                    check(Ground.check(l,p,plan,0)!=null,"obstruction accepted");
                    l.removeBlock(plan.max(),false);
                    System.out.println("FOB_QA "+side+" flat, hole and obstruction PASS");
                }
                var s=sites[i];
                if(s.ticks==450){
                    var pos=s.plan(l).max();
                    l.setBlockAndUpdate(pos,Blocks.GLASS.defaultBlockState());
                    check(Ground.check(l,p,s.plan(l),Rules.due(450,239))!=null,"midway obstruction");
                    l.removeBlock(pos,false);
                    s=sites[i]=Sites.Site.load(s.save());
                    check(s.ticks==450,"resume");
                }
                String reason=Construction.buildTick(l,p,s,ledger,a);
                check(reason==null,side+" "+s.ticks+" "+reason);
                check(s.complete==(s.ticks==900),"timing");
                if(s.ticks%150==0)System.out.println("FOB_QA "+side+" tick="+s.ticks);
                if(s.complete){
                    check(dep.beaconFactionAt(l,s.center).orElseThrow()==side,"binding");
                    for(var piece:s.plan(l).pieces()){
                        check(l.getBlockState(piece.pos()).is(piece.state().getBlock()),"missing block");
                        if(piece.data()!=null)check(l.getBlockEntity(piece.pos()).saveWithoutMetadata().contains("Material"),"panel material");
                    }
                    l.removeBlock(s.center,false);
                    check(dep.beaconFactionAt(l,s.center).isEmpty(),"stale binding");
                }
            }
            if(sites[1].complete){System.out.println("FOB_QA PASS");done=true;}
        }catch(Throwable ex){System.out.println("FOB_QA FAIL "+ex);ex.printStackTrace();done=true;}
    }
}
