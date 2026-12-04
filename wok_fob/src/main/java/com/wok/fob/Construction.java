package com.wok.fob;

import com.mojang.logging.LogUtils;
import com.wok.infantry.ammo.transport.SupplyTransportService;
import com.wok.infantry.deployment.DeploymentService;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.*;
import java.io.IOException;

public final class Construction {
    private static final String TOOL="wok_fob_tool", OLD_NAME="wok_fob_previous_name";
    private static final String NEED="25 格内需要已部署且有建站权限的己方队长或指挥官";
    private static void tell(ServerPlayer p,String text) { p.displayClientMessage(Component.literal(text),true); }
    private static boolean tool(ItemStack stack) {
        return SupplyTransportService.isLargeAmmoCrate(stack) && stack.hasTag() && stack.getTag().getBoolean(TOOL);
    }
    private static boolean issued(ServerPlayer p, ItemStack stack) {
        return DeploymentService.get(p).map(d -> d.isValidIssuedStack(p,stack)).orElse(false);
    }
    private static void consumeEvent(PlayerInteractEvent e) {
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.CONSUME);
    }

    // A damaged site may be impossible to repair in a managed match. Release the reservation
    // explicitly without deleting player blocks or refunding material that has already been used.
    @SubscribeEvent
    public void commands(net.minecraftforge.event.RegisterCommandsEvent e) {
        e.getDispatcher().register(net.minecraft.commands.Commands.literal("wokfob")
            .then(net.minecraft.commands.Commands.literal("cancel").executes(ctx -> {
                ServerPlayer p=ctx.getSource().getPlayerOrException();
                Sites ledger=Sites.get(p.serverLevel().getServer());
                var nearby=ledger.sites.stream().filter(s -> !s.complete && s.dimension.equals(p.level().dimension()))
                        .filter(s -> s.owner.equals(p.getUUID()) || p.hasPermissions(2))
                        .filter(s -> s.center.distToCenterSqr(p.position())<=625)
                        .min(java.util.Comparator.comparingDouble(s -> s.center.distToCenterSqr(p.position())));
                if (nearby.isEmpty()) { tell(p,"25 格内没有可取消的工地"); return 0; }
                ledger.sites.remove(nearby.get());
                ledger.setDirty();
                tell(p,"已取消最近工地并释放名额，保留已建方块，不退还补给箱");
                return 1;
            })));
    }
    // Keep the actual cargo item and its provenance so weight, inventory checks and undo stay consistent.
    @SubscribeEvent(priority=EventPriority.LOW)
    public void air(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        var stack=e.getItemStack();
        if (!SupplyTransportService.isLargeAmmoCrate(stack)) return;
        if (tool(stack)) {
            consumeEvent(e);
            if (!p.isShiftKeyDown()) { tell(p,"右键平地开工，潜行对空右键还原补给箱"); return; }
            var tag=stack.getTag();
            stack.resetHoverName();
            if (tag.contains(OLD_NAME)) stack.getOrCreateTagElement("display").putString("Name",tag.getString(OLD_NAME));
            tag.remove(OLD_NAME); tag.remove(TOOL);
            p.containerMenu.broadcastChanges();
            tell(p,"已还原大型补给箱");
            return;
        }
        if (p.pick(5,1,true).getType()!=HitResult.Type.MISS) return;
        Access a=Access.of(p);
        if (a==null || !issued(p,stack)) return;
        consumeEvent(e);
        if (!a.supervised(p.serverLevel(),p.blockPosition())) { tell(p,NEED); return; }
        var tag=stack.getOrCreateTag();
        if (stack.hasCustomHoverName()) tag.putString(OLD_NAME,tag.getCompound("display").getString("Name"));
        tag.putBoolean(TOOL,true);
        stack.setHoverName(Component.literal("兵站建造工具 · 右键平地施工"));
        p.containerMenu.broadcastChanges();
        tell(p,"朝建造方向右键近端中央，需 9×13 格平地，施工 45 秒");
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public void ground(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !tool(e.getItemStack())) return;
        consumeEvent(e);
        if (e.getFace()!=Direction.UP) { tell(p,"请右键平整地面的上表面"); return; }
        Access a=Access.of(p);
        if (a==null) { tell(p,"未部署或当前编制没有兵站，可潜行对空右键还原补给箱"); return; }
        if (!issued(p,e.getItemStack())) { tell(p,"请使用本次部署领取的大型补给箱"); return; }
        var level=p.serverLevel();
        var center=e.getPos().above().relative(p.getDirection(),5);
        if (!a.supervised(level,center)) { tell(p,NEED); return; }
        Sites ledger=Sites.get(level.getServer());
        ledger.prune(level.getServer());
        if (ledger.sites.stream().filter(s->s.matches(a)).count()>=a.limit()) {
            tell(p,"本编制兵站已达上限，含施工中的兵站"); return;
        }
        var site=new Sites.Site(level.dimension(),center,p.getDirection(),p.getUUID(),a.side().id(),a.formation());
        try {
            var plan=site.plan(level);
            for (var other:ledger.sites) {
                if (!other.complete && other.dimension.equals(level.dimension())
                        && other.plan(level).area().intersects(plan.area())) {
                    tell(p,"与其他兵站工地重叠"); return;
                }
            }
            String reason=Ground.check(level,p,plan,0);
            if (reason!=null) { tell(p,reason); return; }
            for (var piece:plan.pieces()) if (Ground.occupied(level,piece.pos())) {
                tell(p,"施工范围内有人员或实体，请先移开"); return;
            }
        } catch (IOException | RuntimeException ex) {
            LogUtils.getLogger().warn("Cannot prepare FOB",ex);
            tell(p,"兵站模板不可用，未消耗工具。"+ex.getMessage()); return;
        }
        ledger.sites.add(site);
        ledger.setDirty();
        e.getItemStack().shrink(1);
        p.containerMenu.broadcastChanges();
        tell(p,"兵站开始施工，预计 45 秒");
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        var server=e.getServer();
        var ledger=Sites.get(server);
        if (server.getTickCount()%100==0) ledger.prune(server);
        for (var site:ledger.sites) {
            if (site.complete) continue;
            var l=server.getLevel(site.dimension);
            var owner=server.getPlayerList().getPlayer(site.owner);
            if (l==null) continue;
            if (owner==null || owner.serverLevel()!=l || !site.matches(Access.of(owner))) {
                owner=l.players().stream().filter(q -> site.center.distToCenterSqr(q.position())<=625)
                        .filter(q -> site.matches(Access.of(q))).findFirst().orElse(null);
            }
            if (owner==null) continue;
            try {
                String pause=advance(l,owner,site,ledger);
                if (pause!=null && (!pause.equals(site.lastNotice) || server.getTickCount()%80==0))
                    tell(owner,"兵站暂停 · "+pause);
                site.lastNotice=pause==null ? "" : pause;
            } catch (IOException | RuntimeException ex) {
                if (!"error".equals(site.lastNotice)) {
                    LogUtils.getLogger().error("FOB paused at {}",site.center,ex);
                    tell(owner,"兵站施工暂停，请检查模板和服务端日志");
                }
                site.lastNotice="error";
            }
        }
    }

    private String advance(ServerLevel l, ServerPlayer p, Sites.Site site, Sites ledger) throws IOException {
        var a=Access.of(p);
        if (!site.matches(a)) return "建造者需以原编制部署";
        if (!a.supervised(l,site.center)) return NEED;
        return buildTick(l,p,site,ledger,a);
    }

    static String buildTick(ServerLevel l,ServerPlayer p,Sites.Site site,Sites ledger,Access a) throws IOException {
        var plan=site.plan(l);
        int count=plan.pieces().size(), built=Rules.due(site.ticks,count);
        if (!l.hasChunksAt(plan.min(),plan.max())) return "等待区块加载";
        if (Rules.due(site.ticks+1,count)>built) {
            String reason=Ground.check(l,p,plan,built);
            if (reason!=null) return reason;
            var piece=plan.pieces().get(built);
            reason=Ground.place(l,p,piece);
            if (reason!=null) return reason;
            if (built+1==count) {
                // Bind only the beacon we just placed, to the server-selected side. Never run player input as a command.
                try {
                    var service=DeploymentService.get(l.getServer()).orElseThrow();
                    var result=service.bindBeacon(l.getServer().createCommandSourceStack(),a.side(),l,
                            site.center,site.forward.toYRot());
                    if (!result.success()) return result.message();
                    site.complete=true;
                    ledger.numberCompleted();
                } finally {
                    if (!site.complete && l.getBlockState(site.center).is(piece.state().getBlock()))
                        l.removeBlock(site.center,false);
                }
            }
        }
        site.ticks++;
        ledger.setDirty();
        if (site.complete) tell(p,"兵站建造完成，己方部署点已启用");
        else if (site.ticks%20==0 || !site.lastNotice.isEmpty())
            tell(p,"兵站施工 · "+site.ticks/20+" / 45 秒");
        return null;
    }
}
