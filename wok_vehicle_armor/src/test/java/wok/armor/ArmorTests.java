package wok.armor;

import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.joml.*;
import com.atsuishio.superbwarfare.tools.OBB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.world.phys.Vec3;
import java.lang.Math;

public final class ArmorTests {
    private static int assertions;
    private static void ok(boolean value,String name) { assertions++; if(!value) throw new AssertionError(name); }
    private static void eq(double a,double b,String name) { ok(Math.abs(a-b)<1e-7,name+": "+a+" != "+b); }
    private static ClassNode readJar(String jar,String name) throws Exception {
        try (JarFile file=new JarFile(jar)) {
            ClassNode c=new ClassNode(); new ClassReader(file.getInputStream(file.getJarEntry(name+".class"))).accept(c,0); return c;
        }
    }
    private static MethodNode method(ClassNode c,String name,String desc) {
        return c.methods.stream().filter(m->m.name.equals(name)&&(desc==null||m.desc.equals(desc))).findFirst().orElseThrow();
    }
    private static long invokes(MethodNode m,String owner,String name,String desc) {
        long n=0; for(AbstractInsnNode i:m.instructions) if(i instanceof MethodInsnNode call && call.owner.equals(owner)&&call.name.equals(name)&&call.desc.equals(desc)) n++; return n;
    }
    public static void main(String[] args) throws Exception {
        double[] half={2,1,4};
        RayMath.Entry front=RayMath.intersect(new double[]{0,0,10},new double[]{0,0,-1},half,20);
        eq(front.t(),6,"front distance");ok(front.axis()==2&&front.sign()==1,"positive Z is front");
        RayMath.Entry rear=RayMath.intersect(new double[]{0,0,-10},new double[]{0,0,1},half,20);
        ok(rear.axis()==2&&rear.sign()==-1,"rear face");
        for(int axis=0;axis<3;axis++)for(int sign:new int[]{-1,1}) {
            double[] o={0,0,0},d={0,0,0};o[axis]=sign*10;d[axis]=-sign;
            RayMath.Entry e=RayMath.intersect(o,d,half,20);
            ok(e.axis()==axis&&e.sign()==sign,"all six faces");
        }
        ok(RayMath.intersect(new double[]{3,0,10},new double[]{0,0,-1},half,20)==null,"parallel miss");
        ok(RayMath.intersect(new double[]{0,0,10},new double[]{0,0,1},half,20)==null,"backward miss");
        ok(RayMath.intersect(new double[]{0,0,10},new double[]{0,0,-1},half,5)==null,"segment too short");
        eq(RayMath.effective(100,0.5,true,10),200,"oblique armor");
        eq(RayMath.effective(100,0.5,false,10),100,"angle disabled");
        eq(RayMath.effective(100,0,true,10),1000,"grazing cap");
        ok(!RayMath.penetrates(0,0),"zero penetration never inflicts armor damage");
        ok(RayMath.penetrates(100,100),"exact threshold");ok(!RayMath.penetrates(99,100),"below threshold");
        var coefficients = new Profiles.Faces(0.5, 0.75, 0.875, 1.5, 2, 0);
        var hullFrame = new Matrix4d();
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(0, 0, -1)).equals(new DamageEngine.HullDirection("front", .5)), "incoming front damage");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(-1, 0, 0)).equals(new DamageEngine.HullDirection("left", .75)), "incoming left damage");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(1, 0, 0)).equals(new DamageEngine.HullDirection("right", .875)), "incoming right damage");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(0, 0, 1)).equals(new DamageEngine.HullDirection("rear", 1.5)), "incoming rear damage");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(0, -1, 0)).equals(new DamageEngine.HullDirection("roof", 2)), "incoming roof damage");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, new Vec3(0, 1, 0)).equals(new DamageEngine.HullDirection("bottom", 0)), "zero incoming bottom damage");
        var turnedHull = new Matrix4d().translation(12, 4, -6).rotateY(Math.PI / 2);
        ok(DamageEngine.hullDirection(coefficients, turnedHull, new Vec3(-1, 0, 0)).equals(new DamageEngine.HullDirection("front", .5)),
            "hull-relative direction after turn");
        Vec3 vehicleCenter = new Vec3(12, 4, -6);
        Vec3 explosionCenter = new Vec3(10, 4, -6);
        ok(DamageEngine.hullDirection(coefficients, turnedHull, vehicleCenter.m_82546_(explosionCenter)).equals(new DamageEngine.HullDirection("rear", 1.5)),
            "explosion direction from source to hull center");
        ok(DamageEngine.hullDirection(coefficients, hullFrame, Vec3.f_82478_) == null, "missing direction uses the existing damage calculation");
        float strykerGlobal = ((1200f * .008f) * 10f) * 1.5f - .01f;
        eq(DamageEngine.scaleHullDamage(strykerGlobal, 301, 0), 0, "zero suppresses hull loss");
        eq(DamageEngine.scaleHullDamage(strykerGlobal, 301, .5), strykerGlobal / 2, "Stryker front uses half the global result");
        eq(DamageEngine.scaleHullDamage(strykerGlobal, 301, 1), strykerGlobal, "Stryker front at one uses the global result even if FCP computed a different amount");
        eq(DamageEngine.scaleHullDamage(strykerGlobal, 301, 1.5), strykerGlobal * 1.5f, "Stryker rear amplifies the global result");
        eq(DamageEngine.scaleHullDamage(900, 501, .5), 450, "multiply the global result before enforcing the cap");
        eq(DamageEngine.scaleHullDamage(100, 501, Double.MAX_VALUE), 501, "amplified hull loss keeps native cap");
        eq(DamageEngine.scaleHullDamage(0, 501, 1.5), 0, "global immunity remains zero");
        ok(VehicleComponents.failed(0,100,false), "a zero-health component fails before its flag updates");
        ok(VehicleComponents.failed(1,100,true), "destroyed component stays offline during repair");
        ok(!VehicleComponents.failed(1,100,false), "partial damage does not disable an intact component");
        ok(!VehicleComponents.failed(100,100,true), "full health restores operation");
        ok(!VehicleComponents.failed(0,0,true), "absent component does not disable a vehicle");
        eq(VehiclePartHealth.rescale(50, 100, 200), 100, "part health percentage survives cap increase");
        eq(VehiclePartHealth.rescale(80, 200, 50), 20, "part health percentage survives cap decrease");
        eq(VehiclePartHealth.rescale(120, 120, 50), 50, "full part remains full on removal of override");
        eq(VehiclePartHealth.rescale(0, 100, 200), 0, "destroyed part remains destroyed");
        ok(VehicleComponents.failed(VehiclePartHealth.rescale(25, 100, 50), 50, true), "partly repaired turret remains locked");
        CompoundTag savedLimits = new CompoundTag();
        VehiclePartHealth.save(savedLimits, new float[]{150, 250, 275, 280, 300});
        var savedMaxima = savedLimits.m_128469_("wok_armor_part_maxima");
        eq(savedMaxima.m_128457_("turret"), 150, "saved turret maximum is available on entity load");
        eq(VehiclePartHealth.rescale(125, savedMaxima.m_128457_("leftWheel"), 100), 50, "saved maximum preserves percent on profile removal");
        var turretLock = new VehicleStateNetwork.TurretLock(145, UUID.randomUUID(), true, -135f, 12.5f);
        var caps = new VehicleStateNetwork.Limits(Map.of("test:vehicle", Map.of(VehiclePartHealth.Part.TURRET, 183.5f)));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            turretLock.encode(buffer);
            caps.encode(buffer);
            ok(turretLock.equals(VehicleStateNetwork.TurretLock.decode(buffer)), "server local turret angles survive network serialization");
            ok(caps.equals(VehicleStateNetwork.Limits.decode(buffer)), "sparse part maxima survive network serialization");
            ok(!buffer.isReadable(), "vehicle state packets consumed fully");
        } finally { buffer.release(); }
        int track = 1;
        int engine = 2;
        int working = VehicleComponents.workingPart(track, 50, 100, false);
        ok(VehicleComponents.brokePart(working, track, 0), "working component reaching zero triggers a cue");
        ok(!VehicleComponents.brokePart(working, track, 1), "ordinary damage does not trigger a cue");
        ok(!VehicleComponents.brokePart(working, engine, 0), "another component already at zero does not trigger a cue");
        ok(VehicleComponents.workingPart(track, 0, 100, false) == 0, "zero-health part cannot trigger again");
        ok(VehicleComponents.workingPart(track, 50, 100, true) == 0, "part under repair cannot trigger again");
        ok(VehicleComponents.workingPart(track, 0, 0, false) == 0, "missing component cannot trigger a cue");
        ok(VehicleComponents.brokePart(VehicleComponents.workingPart(track, 100, 100, true), track, 0),
            "fully repaired component can trigger one more cue even before the flag clears");
        eq(VehicleComponents.repairedHealth(-20,100,8,400),2,"repair starts from zero after overkill");
        eq(VehicleComponents.repairedHealth(99,100,8,400),100,"repair respects maximum health");
        checkRepairDuration(VehicleComponents.TRACK_REPAIR_TICKS, 400, "track");
        checkRepairDuration(VehicleComponents.ENGINE_REPAIR_TICKS, 1200, "engine");
        checkRepairDuration(VehicleComponents.TURRET_REPAIR_TICKS, 600, "turret");
        ok(VehicleComponents.repairTicksBetween(10,10,true)==0,"duplicate packet does not advance repair");
        ok(VehicleComponents.repairTicksBetween(10,12,true)==2,"one tick of jitter preserves repair rate");
        ok(VehicleComponents.repairTicksBetween(10,12,false)==1,"changing target cannot credit a prior tick");
        ok(VehicleComponents.repairTicksBetween(10,1000,true)==1,"unattended gaps do not advance repair");
        CompoundTag vehicleState=new CompoundTag();
        eq(VehicleComponents.hullFailureThreshold(vehicleState,4,100,.05),.05,"first critical-hull crossing keeps native failure");
        eq(VehicleComponents.hullFailureThreshold(vehicleState,4,100,.05),0,"remaining critically damaged does not erase a repair");
        eq(VehicleComponents.hullFailureThreshold(vehicleState,5,100,.05),.05,"reaching five percent rearms native failure");
        eq(VehicleComponents.hullFailureThreshold(vehicleState,4,100,.05),.05,"falling below the threshold again still causes failure");
        OBB hull=new OBB(new Vector3d(0,1,0),new Vector3d(1,1,2),new Quaterniond(),OBB.Part.BODY);
        OBB left=new OBB(new Vector3d(1.25,0.5,0),new Vector3d(.25,.5,2),new Quaterniond(),OBB.Part.WHEEL_LEFT);
        OBB right=new OBB(new Vector3d(-1.25,0.5,0),new Vector3d(.25,.5,2),new Quaterniond(),OBB.Part.WHEEL_RIGHT);
        var boxes=List.of(hull,left,right);
        RayMath.Entry trackEntry = new RayMath.Entry(0, 1, 0, 1);
        var leftImpact = new DamageEngine.Hit(left, trackEntry, 1);
        var rightImpact = new DamageEngine.Hit(right, trackEntry, 1);
        var bodyImpact = new DamageEngine.Hit(hull, trackEntry, 1);
        var engineBox = new OBB(new Vector3d(0, 1, 1), new Vector3d(.5, .5, .5), new Quaterniond(), OBB.Part.MAIN_ENGINE);
        var engineImpact = new DamageEngine.Hit(engineBox, trackEntry, 1);
        ok(DamageEngine.taczPart(List.of(leftImpact, bodyImpact), false) == OBB.Part.WHEEL_LEFT, "TaCZ direct left track");
        ok(DamageEngine.taczPart(List.of(rightImpact, bodyImpact), false) == OBB.Part.WHEEL_RIGHT, "TaCZ direct right track");
        ok(DamageEngine.taczPart(List.of(bodyImpact, leftImpact), false) == OBB.Part.BODY, "body-first hit stays on the hull");
        ok(DamageEngine.taczPart(List.of(bodyImpact, engineImpact), false) == OBB.Part.MAIN_ENGINE, "interior engine remains hittable");
        ok(DamageEngine.taczPart(List.of(leftImpact, bodyImpact), true) == OBB.Part.BODY, "explosion uses the existing TaCZ target");
        ok(VehicleComponents.repairPart(boxes,new Vec3(4,.5,0),new Vec3(1.5,.5,0),false)==OBB.Part.WHEEL_LEFT,"left track must be the first exposed hit");
        ok(VehicleComponents.repairPart(boxes,new Vec3(-4,.5,0),new Vec3(-1.5,.5,0),false)==OBB.Part.WHEEL_RIGHT,"right track must be the first exposed hit");
        ok(VehicleComponents.repairPart(boxes,new Vec3(0,1,4),new Vec3(0,1,2),false)==OBB.Part.BODY,"body hit cannot select a track");
        ok(VehicleComponents.repairPart(boxes,new Vec3(4,.5,0),new Vec3(2,.5,0),false)==null,"a repair ray cannot reach beyond its native hit");
        ok(VehicleComponents.repairPart(List.of(),new Vec3(4,.5,0),new Vec3(2,.5,0),true)==OBB.Part.BODY,"AABB-only vehicles support body repair without track inference");
        Quaterniond q=new Quaterniond().rotateY(Math.PI/2);
        Vector3d world=q.transform(new Vector3d(0,0,10));
        Vector3d local=q.transformInverse(new Vector3d(world));
        eq(local.z,10,"rotated turret inverse");eq(local.x,0,"rotated turret axis");
        String v="com/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity";
        ClassNode vehicle=readJar(args[1],v);
        ClassNode vectors=readJar(args[1],"com/atsuishio/superbwarfare/entity/vehicle/utils/VehicleVecUtils");
        MethodNode turretTransform=method(vectors,"getTurretTransform",null);
        ok(invokes(turretTransform,v,"getVehicleTransformWithCustomPitch","(F)Lorg/joml/Matrix4d;")==1
            && invokes(turretTransform,v,"getTurretYRot","()F")==1,"SBW converts local turret yaw with the hull matrix");
        MethodNode barrelTransform=method(vectors,"getBarrelTransform",null);
        ok(invokes(barrelTransform,v,"getTurretXRot","()F")==1
            && invokes(barrelTransform,vectors.name,"getTurretTransform","(L"+v+";F)Lorg/joml/Matrix4d;")==1,
            "SBW barrel pitch inherits the turret and hull transforms");
        MethodNode hurt=method(vehicle,"m_6469_","(Lnet/minecraft/world/damagesource/DamageSource;F)Z");
        ok(invokes(hurt,"com/atsuishio/superbwarfare/entity/vehicle/damage/DamageModifier","compute","(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)F")==1,"one redirect target");
        ok(invokes(hurt,v,"onHurt","(FLnet/minecraft/world/entity/Entity;Z)V")==1,"one component commit target");
        ok(invokes(method(vehicle,"onHurt","(FLnet/minecraft/world/entity/Entity;Z)V"),v,"setHealth","(F)V")==1,
            "SBW feedback is independent of the single hull health write");
        ClassNode effect=readJar(args[1],"com/atsuishio/superbwarfare/entity/vehicle/utils/VehicleEffectUtils");
        MethodNode repair=method(effect,"handlePartHealth",null);int constants=0;
        for(AbstractInsnNode i:repair.instructions)if(i instanceof LdcInsnNode l&&Float.valueOf(.0025f).equals(l.cst))constants++;
        ok(constants==5,"five repair constants");
        ClassNode gun=readJar(args[1],"com/atsuishio/superbwarfare/item/gun/GunItem");
        MethodNode shoot=method(gun,"shootBullet","(Lcom/atsuishio/superbwarfare/data/gun/ShootParameters;)Z");
        ok(invokes(shoot,"net/minecraft/server/level/ServerLevel","m_7967_","(Lnet/minecraft/world/entity/Entity;)Z")==1,
            "one mounted shot capture before spawn");
        ClassNode bullet=readJar(args[2],"com/tacz/guns/entity/EntityKineticBullet");
        method(bullet,"getGunId","()Lnet/minecraft/resources/ResourceLocation;");
        method(bullet,"getAmmoId","()Lnet/minecraft/resources/ResourceLocation;");assertions+=2;
        ClassNode commands=new ClassNode();
        new ClassReader(Files.readAllBytes(Path.of(args[3],"wok/armor/WokArmor.class"))).accept(commands,0);
        List<Object> literals=new ArrayList<>();
        for(AbstractInsnNode instruction:method(commands,"commands",null).instructions) {
            if(instruction instanceof LdcInsnNode ldc) literals.add(ldc.cst);
        }
        ok(literals.containsAll(List.of("wok_sbwarmor","reload","status")) && !literals.contains("wokarmor"),
            "new command root and subcommands, no old alias");
        System.out.println("PASS: "+assertions+" assertions (geometry, penetration, config validation, exact SBW/TaCZ bytecode hook compatibility).");
        System.out.println("NOTE: bytecode audit is not a Forge launch or an in-game combat test.");
    }

    private static void checkRepairDuration(int configuredTicks, int expectedTicks, String part) {
        ok(configuredTicks == expectedTicks, part + " duration in server ticks");
        for(float maximum:new float[]{20,50,100,150,218.75f,1000}) {
            float current=0;
            for(int tick=0;tick<expectedTicks-1;tick++) {
                current=VehicleComponents.repairedHealth(current,maximum,1,configuredTicks);
            }
            ok(current<maximum && VehicleComponents.failed(current,maximum,true),part + " still down one tick early, max " + maximum);
            current=VehicleComponents.repairedHealth(current,maximum,1,configuredTicks);
            ok(current==maximum && !VehicleComponents.failed(current,maximum,true),part + " repaired at scheduled tick, max " + maximum);
        }
    }
}
