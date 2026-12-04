package com.wok.fob;

import com.wok.fob.client.StationNames;
import com.wok.infantry.client.*;
import com.wok.infantry.client.screen.*;
import com.wok.infantry.deployment.*;
import com.wok.infantry.battle.Faction;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid="wok_fob",value=Dist.CLIENT)
public class MapCheck {
    static int ticks;
    static boolean setup,landmarks;
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e) {
        var s=e.getServer();
        if(!s.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().endsWith("MapQA"))return;
        if(!landmarks && s.overworld()!=null && !s.getPlayerList().getPlayers().isEmpty()){
            landmarks=true;
            var l=s.overworld();
            // Known landmarks in the disposable world, visible even on an otherwise flat test map.
            for(int x=-32;x<=32;x++)for(int z=-16;z<=32;z++){
                if(Math.abs(x)<=5 && z>=0 && z<=14)continue;
                int d=(x+12)*(x+12)+(z-6)*(z-6);
                var block=d<36?Blocks.WATER:d<55?Blocks.SAND:Math.abs(z-17)<=1?Blocks.GRAVEL:Blocks.GRASS_BLOCK;
                l.setBlock(new BlockPos(x,88,z),Blocks.STONE.defaultBlockState(),2);
                l.setBlock(new BlockPos(x,89,z),block.defaultBlockState(),2);
            }
        }
        if(setup || e.phase!=TickEvent.Phase.END || s.getPlayerList().getPlayers().isEmpty())return;
        var p=s.getPlayerList().getPlayers().get(0);
        if(p.tickCount<25)return;
        setup=true;
        var l=s.overworld();
        var dep=DeploymentService.get(s).orElseThrow();
        var ledger=Sites.get(s);
        var first=ledger.sites.get(0);
        for(int i=1;i<=2;i++){
            var pos=first.center.offset(i==1?18:-18,0,16);
            l.setBlockAndUpdate(pos,ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("wok_infantry:deployment_beacon")).defaultBlockState());
            System.out.println("MAPQA bind "+dep.bindBeacon(s.createCommandSourceStack(),Faction.BLUE,l,pos,0));
            if(i==1 && ledger.sites.size()==1){
                var second=new Sites.Site(l.dimension(),pos,Direction.SOUTH,p.getUUID(),"blue","test");
                second.complete=true;second.ticks=900;ledger.sites.add(second);ledger.setDirty();
            }
        }
        System.out.println("MAPQA points "+dep.pointsFor(p));
        dep.pointsFor(p).stream().filter(q->q.position().equals(first.center.above())).findFirst().ifPresent(q->System.out.println("MAPQA select "+dep.selectPoint(p,q.id())));
    }
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null)return;
        int t=++ticks;
        if(t==45){mc.options.guiScale().set(1);mc.resizeDisplay();BattleClientActions.requestSnapshot();}
        if(t==80||t==160||t==240||t==320){
            mc.options.guiScale().set(t<240?1:3);mc.resizeDisplay();
            if(t==80||t==240)mc.setScreen(SquadScreen.forTab(null,BattleTab.DEPLOYMENT));
            else mc.setScreen(new TacticalMapScreen(null));
            var snap=ClientBattleState.snapshot();
            System.out.println("MAPQA size "+mc.screen.width+"x"+mc.screen.height+" snapshot="+(snap!=null));
            if(snap!=null)for(var p:snap.deployment().points())System.out.println("MAPQA name "+p.kind()+" "+StationNames.title(p.id()));
        }
        if(t==90)System.out.println("MAPQA viewer "+mc.level.dimension());
        if(t==170 || t==330)mc.screen.mouseScrolled(t==170?345:96,mc.screen.height*0.50,8);
        if(t==135||t==215||t==295||t==375)
            Screenshot.grab(mc.gameDirectory,"map-"+t+".png",mc.getMainRenderTarget(),msg->System.out.println("MAPQA "+msg.getString()));
        if(t==383)mc.getSingleplayerServer().execute(()->{
            var s=mc.getSingleplayerServer();
            var ledger=Sites.get(s);
            var first=ledger.sites.get(0);
            var second=ledger.sites.get(1);
            var copy=Sites.load(ledger.save(new net.minecraft.nbt.CompoundTag()));
            if(copy.sites.get(0).number!=1 || copy.sites.get(1).number!=2)throw new AssertionError("save");
            s.overworld().removeBlock(first.center,false);
            ledger.prune(s);ledger.numberCompleted();
            if(ledger.sites.size()!=1 || second.number!=2)throw new AssertionError("renumber");
            System.out.println("MAPQA persistent numbering and removal PASS");
        });
        if(t==407)mc.stop();
    }
}
