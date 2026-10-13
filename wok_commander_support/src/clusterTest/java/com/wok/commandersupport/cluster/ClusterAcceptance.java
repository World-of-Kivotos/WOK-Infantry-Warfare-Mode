package com.wok.commandersupport.cluster;

import com.mojang.blaze3d.platform.NativeImage;
import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.registry.CommanderSupportEntities;
import com.wok.infantry.battle.*;
import com.wok.infantry.client.ClientBattleState;
import com.wok.infantry.client.map.TacticalSupportMapPresentationRegistry;
import com.wok.infantry.client.screen.TacticalMapScreen;
import com.wok.infantry.support.*;
import com.wok.infantry.support.adapter.SupportSpawnContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Real Forge client/server acceptance, excluded from the released JAR. */
@Mod.EventBusSubscriber(modid = WokCommanderSupportMod.MOD_ID, value = Dist.CLIENT)
public final class ClusterAcceptance {
    private static final List<String> checks = new ArrayList<>();
    private static int ticks, stage, stageTick, spawnCount, peakSpawn, tickSpawns, fragmentHits;
    private static long firstImpact=-1,lastImpact=-1;
    private static boolean opened, finished;
    private static CompletableFuture<Void> work;
    private static String capture;
    private static Husk near,far,wall,roof,pulse,openPassenger,closedPassenger;
    private static Entity tank,openVehicle;
    private static float tankHealth,bareLoss;
    private static final boolean FULL=Boolean.getBoolean("wok.cluster.full");
    private static final List<Husk> targets=new ArrayList<>();
    private static final Map<Integer,Integer> impacts=new TreeMap<>();
    private static final UUID CALL=new UUID(8123,61541);
    private static ClusterProvider provider;
    private static ServerPlayer owner;
    private static long strikeStart=-1;
    private static BattleSnapshot mapSnapshot;
    private static long tickStart;
    private static final List<Double> tickMillis=new ArrayList<>();

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || finished) return;
        Minecraft mc=Minecraft.getInstance();
        try {
            if(++ticks>5000) throw new IllegalStateException("acceptance timeout stage="+stage);
            if(mc.player==null || mc.getSingleplayerServer()==null) {
                if (mc.screen instanceof net.minecraft.client.gui.screens.DatapackLoadFailureScreen)
                    throw new IllegalStateException("Isolated test world datapack loading failed; inspect client log");
                if(opened && mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen
                        && mc.screen.getTitle().getString().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental").getString())) {
                    // Only this newly created, disposable test world; accept the experimental data-pack notice.
                    for(var child:mc.screen.children()) if(child instanceof net.minecraft.client.gui.components.Button b
                            && b.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable("gui.proceed").getString())) {b.onPress();break;}
                }
                if(ticks%100==0) {
                    log("loading_screen="+(mc.screen==null?"none":mc.screen.getClass().getName()));
                    if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof net.minecraft.client.gui.components.Button b)log("loading_button="+b.getMessage().getString());
                    capture="loading.png";
                }
                if(!opened && mc.screen instanceof TitleScreen) {
                    opened=true; prepare(mc); mc.createWorldOpenFlows().loadLevel(mc.screen,"cluster_test");
                }
                return;
            }
            if(work!=null) { if(!work.isDone()) return; work.join();work=null; }
            if(mapSnapshot!=null) ClientBattleState.update(mapSnapshot);
            switch(stage) {
                case 0 -> {
                    check(ModList.get().isLoaded("superbwarfare")==FULL,"expected optional SBW installation");
                    onServer(p->{
                        owner=p;
                        check(com.wok.infantry.deployment.DeploymentService.get(p).orElseThrow()
                                .setVehicleTestMode(p.server.createCommandSourceStack(),p,true).success(), "fixture player released from deployment containment");
                        p.setGameMode(GameType.CREATIVE);
                        p.teleportTo(0,106,0);
                        ServerLevel l=p.serverLevel();
                        l.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                        l.setDayTime(6000);
                        l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());
                        if (Boolean.getBoolean("wok.cluster.sbwCompatibility")) SbwCompatibilityAcceptance.run(p, ClusterAcceptance::log);
                        for(int x=-75;x<=145;x++) for(int z=-75;z<=75;z++) {
                            l.setBlock(new BlockPos(x,100,z),Blocks.STONE.defaultBlockState(),2);
                            for(int y=101;y<=106;y++) l.setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),2);
                        }
                        var ds=ClusterFragments.damage(l,null,null,"cluster_frag",new Vec3(0,101,0));
                        check(ds.is(DamageTypeTags.IS_EXPLOSION),"fragment type is explosion at runtime");
                        check(!ds.is(DamageTypeTags.BYPASSES_ARMOR),"fragments respect armor at runtime");
                        check(ds.is(DamageTypeTags.BYPASSES_COOLDOWN),"only fragment type bypasses hurt cooldown");
                        near=mob(l,2,101,0,200);far=mob(l,6,101,0,200);
                        wall=mob(l,5,101,20,200);roof=mob(l,20,101,20,200);pulse=mob(l,2,101,40,200);
                        for(int z=17;z<=23;z++) for(int y=101;y<=105;y++) l.setBlock(new BlockPos(2,y,z),Blocks.STONE.defaultBlockState(),2);
                        for(int x=17;x<=23;x++) for(int z=17;z<=23;z++) l.setBlock(new BlockPos(x,103,z),Blocks.STONE.defaultBlockState(),2);
                        check(ClusterFragments.exposure(l,p,wall,new Vec3(0,101.25,20))==0,"solid wall blocks every body sample");
                        check(ClusterFragments.exposure(l,p,roof,new Vec3(20,104.25,20))==0,"solid roof blocks every body sample");
                        ClusterFragments.apply(l,null,p,0,101.25,0);
                        ClusterFragments.apply(l,null,p,0,101.25,20);
                        ClusterFragments.apply(l,null,p,20,104.25,20);
                        pulse.invulnerableTime=18;
                        for(int i=0;i<5;i++) ClusterFragments.apply(l,null,p,0,101.25,40);
                    }); next();
                }
                case 1 -> {
                    if(ticks-stageTick<20)return;
                    onServer(p->{
                        log("damage_probe near="+near.getHealth()+" far="+far.getHealth()+" wall="+wall.getHealth()+" roof="+roof.getHealth()+" pulse="+pulse.getHealth()+" hits="+fragmentHits);
                        check(near.getHealth()<far.getHealth() && far.getHealth()<200,"near damage exceeds edge damage");
                        check(wall.getHealth()==200 && roof.getHealth()==200,"wall and roof prevent runtime damage");
                        check(Math.abs(pulse.getHealth()-128)<.01,"five close bursts capped at 72 in one pulse");
                        check(fragmentHits==3,"near, edge and capped target each receive one fragment pulse");
                        log("single_burst_near_loss="+(200-near.getHealth())+" edge_loss="+(200-far.getHealth()));
                        // A real opening exposes only part of a tall target.
                        p.serverLevel().setBlock(new BlockPos(2,102,20),Blocks.AIR.defaultBlockState(),2);
                        double window=ClusterFragments.exposure(p.serverLevel(),p,wall,new Vec3(0,102.4,20));
                        check(window>0 && window<=1,"an opening admits fragments");
                        if(FULL) vehicleSetup(p);
                    });next();
                }
                case 2 -> {
                    // Allow player dimension-change immunity and vehicle spawn protection to expire.
                    if(ticks-stageTick<100)return;
                    onServer(p->{ if(FULL) {
                        check(ClusterFragments.enclosedPassenger(closedPassenger),"SBW enclosed seat recognized");
                        check(!ClusterFragments.enclosedPassenger(openPassenger),"open gunner seat remains exposed");
                        ClusterFragments.apply(p.serverLevel(),null,p,closedPassenger.getX()+1,closedPassenger.getY()+.8,closedPassenger.getZ());
                        ClusterFragments.apply(p.serverLevel(),null,p,openPassenger.getX()+1,openPassenger.getY()+.8,openPassenger.getZ());
                        var bomb=new ClusterBombletEntity(CommanderSupportEntities.CLUSTER_BOMBLET.get(),p.serverLevel());
                        bomb.setPos(tank.position().add(0,1,0));bomb.owner(p);
                        ClusterBursts.burst(p.serverLevel(),bomb,tank.getX(),tank.getY()+1,tank.getZ());
                        bomb.discard();
                    }});next();
                }
                case 3 -> {
                    if(ticks-stageTick<15)return;
                    onServer(p->{if(FULL) {
                        check(closedPassenger.getHealth()==200,"enclosed occupant remains unharmed");
                        check(openPassenger.getHealth()<200,"exposed occupant is damaged");
                        float remaining=(float)invoke(tank,"getHealth");
                        check(remaining>tankHealth*.90F && remaining<=tankHealth,"heavy vehicle takes at most minor damage");
                        log("tank_health_before="+tankHealth+" after="+remaining);
                        p.setGameMode(GameType.SURVIVAL);p.teleportTo(120,101,0);resetBody(p);
                        ClusterFragments.apply(p.serverLevel(),null,null,125,101.25,0);
                    }});next();
                }
                case 4 -> {
                    if(ticks-stageTick<15)return;
                    onServer(p->{if(FULL) {
                        CompoundTag body=p.getPersistentData().getCompound("wok_body_health");
                        log("body_probe mode="+p.gameMode.getGameModeForPlayer()+" invulnerable="+p.isInvulnerable()+" data="+body);
                        int damaged=0;
                        for(String key:body.getAllKeys()) if(body.contains(key+"_maximum") && body.getFloat(key)<body.getFloat(key+"_maximum")) damaged++;
                        check(damaged==7,"actual body-health integration distributes damage across seven parts");
                        bareLoss=bodyLoss(p);
                        var armor=ForgeRegistries.ITEMS.getValues().stream().filter(i->i instanceof ArmorItem a && a.getEquipmentSlot()==EquipmentSlot.CHEST
                                && ForgeRegistries.ITEMS.getKey(i).getNamespace().equals("wok_infantry_armor")).findFirst().orElseThrow();
                        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(armor));resetBody(p);
                        ClusterFragments.apply(p.serverLevel(),null,null,125,101.25,0);
                    }});next();
                }
                case 5 -> {
                    if(ticks-stageTick<15)return;
                    onServer(p->{
                        if(FULL) {
                            float protectedLoss=bodyLoss(p);
                            check(protectedLoss<bareLoss,"independent armor reduces actual body-health loss");
                            log("body_health_naked_loss="+bareLoss+" armored_loss="+protectedLoss);
                            p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);resetBody(p);
                            closedPassenger.discard();openPassenger.discard();tank.discard();openVehicle.discard();
                        }
                        p.setGameMode(GameType.CREATIVE); p.teleportTo(p.serverLevel(),0,140,0,180,65);p.setNoGravity(true);
                        near.discard();far.discard();wall.discard();roof.discard();pulse.discard();
                        for(int x=-70;x<=70;x++) for(int z=-70;z<=70;z++) for(int y=101;y<=105;y++)
                            p.serverLevel().setBlock(new BlockPos(x,y,z),Blocks.AIR.defaultBlockState(),2);
                        for(double radius:new double[]{15,35,55}) for(int n=0;n<24;n++) targets.add(mob(p.serverLevel(),radius*Math.cos(n*Math.PI/12),101,radius*Math.sin(n*Math.PI/12),20));
                        provider=new ClusterProvider();
                        if(FULL) check(provider.availability().available(),"live SBW provider is available");
                        strikeStart=FULL ? p.serverLevel().getGameTime()+10 : -1;spawnCount=0;impacts.clear();fragmentHits=0;
                    });next();
                }
                case 6 -> {
                    if(!FULL) {check(!provider.availability().available(),"without SBW the skill reports unavailable while the module loads");next();break;}
                    if(mc.screen!=null)mc.setScreen(null);
                    if(ticks-stageTick==50) capture="rain.png";
                    if(ticks-stageTick<175)return;
                    onServer(p->{
                        check(spawnCount==180,"actual provider released all 180 entities");
                        check(peakSpawn<=4,"actual server releases at most four entities per tick");
                        check(ClusterBomblets.tracked(CALL)==0,"no tracked bomblets remain after the strike");
                        for(int ring=0;ring<3;ring++) {
                            int hit=0,dead=0;
                            for(int i=ring*24;i<(ring+1)*24;i++) { Husk h=targets.get(i);if(h.getHealth()<20) hit++;if(!h.isAlive())dead++; }
                            log("runtime_ring_"+new int[]{15,35,55}[ring]+"_blocks hit="+hit+"/24 dead="+dead+"/24");
                            check(hit>=20,"runtime ring "+ring+" exposes at least 20/24 targets");
                        }
                        check(p.serverLevel().getBlockState(new BlockPos(0,100,0)).is(Blocks.STONE),"cover/ground remains intact");
                        Collections.sort(tickMillis);
                        log("strike_tick_ms_median="+percentile(.5)+" p95="+percentile(.95)+" max="+percentile(1));
                        log("fragment_impact_span_ticks="+(lastImpact-firstImpact));
                        var cancel=new UUID(42,42);
                        var b=new ClusterBombletEntity(CommanderSupportEntities.CLUSTER_BOMBLET.get(),p.serverLevel());
                        b.aim(0,101,0,20);p.serverLevel().addFreshEntity(b);ClusterBomblets.remember(cancel,b);ClusterBomblets.abandon(cancel);
                        check(b.isRemoved() && ClusterBomblets.tracked(cancel)==0,"mission cancellation removes airborne entities");
                        var unarmed=new ClusterBombletEntity(CommanderSupportEntities.CLUSTER_BOMBLET.get(),p.serverLevel());
                        unarmed.tick();check(unarmed.isRemoved(),"unarmed summon is safely discarded");
                    });next();
                }
                case 7 -> {
                    prepareMap(mc,1);next();
                }
                case 8 -> {
                    if(ticks-stageTick<45)return;
                    check(mc.screen.width==960 && mc.screen.height==720,"large tactical map logical resolution");
                    capture="map-960x720.png";next();
                }
                case 9 -> {if(capture!=null)return;prepareMap(mc,3);next();}
                case 10 -> {
                    if(ticks-stageTick<45)return;
                    check(mc.screen.width==320 && mc.screen.height==240,"narrow tactical map logical resolution");
                    capture="map-320x240.png";next();
                }
                case 11 -> {if(capture==null)finish("PASS",null);}
            }
        } catch(Throwable t) { finish("FAIL",t); }
    }
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent event) {
        if(strikeStart<0 || finished)return;
        if(event.phase==TickEvent.Phase.START) {tickStart=System.nanoTime();tickSpawns=0;return;}
        try {
            ServerLevel l=owner.serverLevel();long elapsed=l.getGameTime()-strikeStart;
            if(elapsed>=0 && elapsed<ClusterBomb.STEP_COUNT*2L && elapsed%2==0) {
                int step=(int)elapsed/2;
                var context=new SupportSpawnContext(l,owner,CALL,WokCommanderSupportMod.clusterBombDefinition(),
                        SupportTarget.point(l.dimension().location(),0,0),step,Faction.BLUE);
                if(FULL) provider.executeStep(context);
                else if(step<ClusterBomb.WAVES) for(var plan:ClusterFirePlan.wave(CALL,0,0,step)) {
                    var b=new ClusterBombletEntity(CommanderSupportEntities.CLUSTER_BOMBLET.get(),l);
                    b.aim(plan.x(),101.25,plan.z(),20);b.owner(owner);l.addFreshEntity(b);ClusterBomblets.remember(CALL,b);
                }
            }
            peakSpawn=Math.max(peakSpawn,tickSpawns);
            if(elapsed>=0 && elapsed<=115)tickMillis.add((System.nanoTime()-tickStart)/1e6);
        }catch(Throwable t){Minecraft.getInstance().execute(()->finish("FAIL",t));}
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent e) {
        if(!e.getLevel().isClientSide() && e.getEntity() instanceof ClusterBombletEntity && strikeStart>=0) {spawnCount++;tickSpawns++;}
    }
    @SubscribeEvent public static void hurt(LivingHurtEvent e) {
        if(e.getSource().typeHolder().unwrapKey().orElseThrow().location().equals(ClusterFragments.id())) {
            fragmentHits++;
            if(strikeStart>=0) {long now=e.getEntity().level().getGameTime();if(firstImpact<0)firstImpact=now;lastImpact=now;}
        }
    }
    private static void vehicleSetup(ServerPlayer p) {
        ServerLevel l=p.serverLevel();
        tank=entity(l,"superbwarfare:t_90a",80,101,20);openVehicle=entity(l,"superbwarfare:wheel_chair",100,101,20);
        tankHealth=(float)invoke(tank,"getHealth");
        closedPassenger=mob(l,80,102,20,200);openPassenger=mob(l,100,102,20,200);
        check(closedPassenger.startRiding(tank,true),"closed test seat mounted");
        check(openPassenger.startRiding(openVehicle,true),"open test seat mounted");
    }
    private static Entity entity(ServerLevel l,String id,double x,double y,double z) {
        var type=ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(id));
        if(type==null)throw new IllegalStateException("missing test entity "+id);
        Entity e=type.create(l);e.setPos(x,y,z);e.setNoGravity(true);l.addFreshEntity(e);return e;
    }
    private static Husk mob(ServerLevel l,double x,double y,double z,float health) {
        Husk e=EntityType.HUSK.create(l);e.setNoAi(true);e.setSilent(true);e.setNoGravity(true);e.setPersistenceRequired();
        e.getAttribute(Attributes.ARMOR).setBaseValue(0);
        e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);e.setHealth(health);e.setPos(x,y,z);l.addFreshEntity(e);return e;
    }
    private static void resetBody(ServerPlayer p){p.getPersistentData().remove("wok_body_health");p.setHealth(20);p.invulnerableTime=0;}
    private static float bodyLoss(ServerPlayer p){CompoundTag b=p.getPersistentData().getCompound("wok_body_health");float loss=0;for(String k:b.getAllKeys())if(b.contains(k+"_maximum"))loss+=b.getFloat(k+"_maximum")-b.getFloat(k);return loss;}
    private static Object invoke(Object o,String method){try{return o.getClass().getMethod(method).invoke(o);}catch(Exception e){throw new RuntimeException(e);}}
    private static void prepareMap(Minecraft mc,int scale) throws Exception {
        mc.options.guiScale().set(scale);mc.resizeDisplay();
        check(TacticalSupportMapPresentationRegistry.guidanceRadius(ClusterBomb.ID).orElse(0)==60,"main coverage ring reads live 60-block parameter");
        check(TacticalSupportMapPresentationRegistry.zoneLabel(ClusterBomb.ID).contains("cluster_coverage"),"coverage label does not say laser guidance");
        var option=new SupportOptionView(ClusterBomb.ID,ClusterBomb.translationKey(),ClusterBomb.displayName(),ClusterBomb.shortName(),SupportTargetMode.POINT,67,true,"",0,true);
        var mission=new SupportMissionView(CALL,ClusterBomb.ID,mc.level.dimension().location(),0,0,0,0,mc.level.getGameTime()+200,57);
        var support=new SupportView(List.of(option),List.of(mission),mc.level.getGameTime(),91,true,"");
        // Explicit UI fixture data; no real battle/formation configuration is changed.
        mapSnapshot=new BattleSnapshot(mc.player.getUUID(),Faction.BLUE,null,false,true,1,1,40,9,
                List.of(),List.of(),List.of(),new PermissionView(false,false,false,false,true,true,false),List.of(),support,
                new com.wok.infantry.deployment.DeploymentView(com.wok.infantry.deployment.DeploymentPhase.ACTIVE,
                        1,mc.level.getGameTime(),0,0,null,false,false,false,false,List.of()),System.currentTimeMillis(),92);
        ClientBattleState.update(mapSnapshot);
        TacticalMapScreen screen=new TacticalMapScreen(null);mc.setScreen(screen);
        setField(screen,"centerWorldX",0D);setField(screen,"centerWorldZ",0D);setField(screen,"centerInitialized",true);
        setField(screen,"centeredDimension",mc.level.dimension().location());setField(screen,"zoom",scale==1?2.0D:.65D);
    }
    private static void setField(Object target,String name,Object value)throws Exception {var f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    private static double percentile(double q){return tickMillis.isEmpty()?0:tickMillis.get(Math.min(tickMillis.size()-1,(int)(q*tickMillis.size())));}
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent e) {
        if(e.phase!=TickEvent.Phase.END || capture==null || finished)return;
        try(NativeImage image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            Files.createDirectories(results());image.writeToFile(results().resolve(capture));capture=null;
        }catch(Throwable t){finish("FAIL",t);}
    }
    private static void prepare(Minecraft mc)throws Exception {
        Path path=mc.gameDirectory.toPath().resolve("saves/cluster_test/level.dat");CompoundTag root=NbtIo.readCompressed(path.toFile());CompoundTag d=root.getCompound("Data");
        root.remove("fml"); root.remove("FML");
        CompoundTag dims=d.getCompound("WorldGenSettings").getCompound("dimensions");for(String id:List.copyOf(dims.getAllKeys()))if(!id.startsWith("minecraft:"))dims.remove(id);
        ListTag enabled=new ListTag();enabled.add(StringTag.valueOf("vanilla"));d.getCompound("DataPacks").put("Enabled",enabled);d.remove("Player");d.putString("LevelName","Cluster isolated acceptance");NbtIo.writeCompressed(root,path.toFile());
    }
    private static void onServer(Consumer<ServerPlayer> action){Minecraft mc=Minecraft.getInstance();UUID id=mc.player.getUUID();work=mc.getSingleplayerServer().submit(()->action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));}
    private static void next(){stage++;stageTick=ticks;}
    private static void check(boolean pass,String label){if(!pass)throw new IllegalStateException(label);log("PASS "+label);}
    private static void log(String s){checks.add(s);WokCommanderSupportMod.LOGGER.info("CLUSTER_ACCEPTANCE {}",s);}
    private static Path results(){return Minecraft.getInstance().gameDirectory.toPath().resolve("cluster-results");}
    private static void finish(String status,Throwable failure){if(finished)return;finished=true;if(failure!=null){checks.add("FAIL "+failure);WokCommanderSupportMod.LOGGER.error("Cluster acceptance failed",failure);}try{Files.createDirectories(results());Files.writeString(results().resolve("result.txt"),"status="+status+"\n"+String.join("\n",checks));}catch(Exception e){WokCommanderSupportMod.LOGGER.error("Cannot write acceptance",e);}Minecraft.getInstance().stop();}
}
