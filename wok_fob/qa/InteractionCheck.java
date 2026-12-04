package com.wok.fob;

import com.wok.infantry.battle.*;
import com.wok.infantry.deployment.DeploymentService;
import com.wok.infantry.server.FormationService;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.registries.ForgeRegistries;

final class InteractionCheck {
    static int started;
    static void ok(ActionResult r){WorldCheck.check(r.success(),r.toString());}
    static void run(int t, ServerLevel l, ServerPlayer p) throws Exception {
        var server=l.getServer();
        var dep=DeploymentService.get(server).orElseThrow();
        var battle=BattleService.get(server).orElseThrow();
        var formations=FormationService.get(server).orElseThrow();
        var feet=new BlockPos(1,90,0);
        var hand=InteractionHand.MAIN_HAND;
        if(t==50){
            for(var pos:BlockPos.betweenClosed(-6,89,-2,7,89,16))l.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            ok(dep.setMainBaseAt(server.createCommandSourceStack(),Faction.BLUE,l,feet,0));
            ok(formations.forceAssign(p,p,"academy","default"));
            ok(battle.createSquad(p,SquadCallsign.ALPHA));
            System.out.println("FOB_QA assigned leader");
        }
        if(t<60)return;
        if(started==0){
            if(t>520)throw new AssertionError("deployment timeout");
            var select=dep.selectPoint(p,dep.mainBase(Faction.BLUE).orElseThrow().id());
            var deployed=dep.deploy(p);
            if(!deployed.success()){
                if(t%50==0) System.out.println("FOB_QA waiting "+select+" "+deployed);
                return;
            }
            p.teleportTo(l,1.5,90,0.5,0,-90);
            var stack=new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("dragonrise_reforge:ammo_supply_station")));
            com.wok.infantry.deployment.KitProvenance.stampTransportCargo(stack,dep.sessionId(),p.getUUID(),dep.activeIssueToken(p).orElseThrow());
            p.setItemInHand(hand,stack);
            var air=new PlayerInteractEvent.RightClickItem(p,hand);
            MinecraftForge.EVENT_BUS.post(air);
            WorldCheck.check(stack.hasTag() && stack.getTag().getBoolean("wok_fob_tool"),"conversion "+Access.of(p)+" "+air.isCanceled());
            var target=feet.below().south(2);
            var hit=new BlockHitResult(Vec3.atCenterOf(target),Direction.UP,target,false);
            var obstruction=target.above(3);
            l.setBlockAndUpdate(obstruction,Blocks.GLASS.defaultBlockState());
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p,hand,target,hit));
            WorldCheck.check(!stack.isEmpty() && Sites.get(server).sites.isEmpty(),"blocked start consumed tool");
            l.removeBlock(obstruction,false);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p,hand,target,hit));
            WorldCheck.check(stack.isEmpty() && Sites.get(server).sites.size()==1,"start failed");
            started=t;
            System.out.println("FOB_QA conversion, blocked retry, consumption PASS");
            return;
        }
        var site=Sites.get(server).sites.get(0);
        if(t==started+50)p.teleportTo(l,40,90,0,0,0);
        if(t==started+55){
            WorldCheck.check(site.ticks<=51,"leader absence did not pause");
            p.teleportTo(l,1.5,90,0.5,0,0);
            System.out.println("FOB_QA supervision pause PASS");
        }
        if(t%100==0)System.out.println("FOB_QA interaction "+site.ticks+" "+site.lastNotice);
        if(t>started+950)throw new AssertionError("stalled "+site.ticks+" "+site.lastNotice);
        if(site.complete){
            WorldCheck.check(site.ticks==900 && dep.beaconFactionAt(l,site.center).orElseThrow()==Faction.BLUE,"binding");
            System.out.println("FOB_QA interaction PASS");
            WorldCheck.done=true;
        }
    }
}
