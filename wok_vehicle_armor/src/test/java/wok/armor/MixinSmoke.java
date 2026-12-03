package wok.armor;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

public final class MixinSmoke {
    public static void main(String[] args)throws Exception {
        MixinBootstrap.init();
        MixinEnvironment env=MixinEnvironment.getCurrentEnvironment();
        boolean fcp=args.length>1;
        env.setSide(args.length>2?MixinEnvironment.Side.CLIENT:MixinEnvironment.Side.SERVER);
        env.setObfuscationContext("searge");
        if(fcp)Mixins.addConfiguration("fcp-armor-smoke.mixins.json");
        Mixins.addConfiguration("wok-vehicle-armor.mixins.json");
        var ctor=Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
        ctor.setAccessible(true);
        IMixinTransformer transformer=(IMixinTransformer)ctor.newInstance();
        List<String> targets=new ArrayList<>(List.of(
            "com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity",
            "com.atsuishio.superbwarfare.entity.vehicle.damage.DamageModifier",
            "com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleEffectUtils",
            "com.atsuishio.superbwarfare.item.gun.special.RepairToolItem",
            "com.atsuishio.superbwarfare.item.gun.GunItem",
            "com.tacz.guns.util.block.ProjectileExplosion",
            "com.atsuishio.superbwarfare.tools.CustomExplosion"));
        if(fcp) targets.add("frontline.combat.fcp.balance.VehicleArmor");
        for(String name:targets) {
            byte[] original;
            try(InputStream in=MixinSmoke.class.getClassLoader().getResourceAsStream(name.replace('.','/')+".class")) { original=in.readAllBytes(); }
            byte[] result=transformer.transformClassBytes(name,name,original);
            if(Arrays.equals(original,result))throw new AssertionError("No transformation: "+name);
            if(name.endsWith("base.VehicleEntity")) {
                ClassNode node=new ClassNode();new ClassReader(result).accept(node,0);
                MethodNode hurt=node.methods.stream().filter(m->m.name.equals("m_6469_")).findFirst().orElseThrow();
                int gate=call(hurt,"wok$armor"), weakness=call(hurt,"getDamageModifier");
                int compute=call(hurt,fcp?"fcp$squadDamage":"compute"), hull=call(hurt,"wok$handleHullDamage");
                int part=call(hurt,"wok$resolvePart");
                if(gate<0 || !(gate<weakness && weakness<compute && compute<part && part<hull)) {
                    throw new AssertionError("Gate/FCP/native damage and part capture order");
                }
                MethodNode gateHandler=node.methods.stream().filter(m->m.name.contains("wok$armor")).findFirst().orElseThrow();
                if(call(gateHandler,"setReturnValue")<0)throw new AssertionError("Blocked hit must cancel hurt");
                verifyCall(node,"m_6075_","wok$stopDrive");
                verifyCall(node,"m_6075_","wok$refreshComponents");
                verifyCall(node,"m_8097_","wok$defineNativeHealth");
                verifyCall(node,"m_8097_","wok$recordInitialMaxima");
                verifyCall(node,"getTurretMaxHealth","wok$turretMaximum");
                verifyCall(node,"getLeftWheelMaxHealth","wok$leftMaximum");
                verifyCall(node,"getRightWheelMaxHealth","wok$rightMaximum");
                verifyCall(node,"getMainEngineMaxHealth","wok$mainMaximum");
                verifyCall(node,"getSubEngineMaxHealth","wok$subMaximum");
                verifyCall(node,"setTurretHealth","wok$checkTurretHealth");
                verifyCall(node,"m_6478_","wok$stopDisplacement");
                verifyCall(node,"towedTick","wok$stopTowedMotion");
                verifyCall(node,"setTurretYRot","wok$lockTurretYaw");
                verifyCall(node,"setTurretXRot","wok$lockTurretPitch");
                verifyCall(node,"m_7378_","wok$beginReadingOrientation");
                verifyCall(node,"m_7378_","wok$restorePartMaxima");
                verifyCall(node,"m_7380_","wok$savePartMaxima");
                verifyCall(node,"readSpawnData","wok$endReadingOrientation");
                MethodNode updateLock = node.methods.stream().filter(m -> m.name.contains("wok$updateTurretLock")).findFirst().orElseThrow();
                if (call(updateLock,"m_146908_") >= 0 || call(updateLock,"m_146909_") >= 0
                        || call(updateLock,"updateTurret") < 0) throw new AssertionError("Server transmits local turret angles without adding hull rotation");
                MethodNode capture = find(node, "wok$resolvePart");
                for (String entry : List.of("workingParts", "isBlast", "unconfiguredTaczTrack", "sbw$getCurrentHitPart")) {
                    if (call(capture, entry) < 0) throw new AssertionError("Part resolver must call " + entry);
                }
                MethodNode hullHandler = find(node, "wok$handleHullDamage");
                int sound=call(hullHandler,"send"), feedback=call(hullHandler,"onHurt");
                if (sound < 0 || sound >= feedback || hullHandler.tryCatchBlocks.isEmpty()) {
                    throw new AssertionError("Component cue precedes scoped native hit feedback");
                }
                int direction = call(hullHandler,"hullDirection"), scale = call(hullHandler,"scaleHullDamage");
                if (direction < 0 || !(direction < scale && scale < feedback) || call(hurt,"scaleHullDamage") >= 0
                        || call(hullHandler,"m_213846_") <= feedback) {
                    throw new AssertionError("The global result is scaled only after component damage, and reported after the hull write");
                }
                verifyCall(node,"onHurt","min");
                verifyCall(node,"onHurt","wok$writeHullHealth");
                MethodNode hullWrite = find(node, "wok$writeHullHealth");
                int index = 0;
                int guard = -1;
                for (AbstractInsnNode instruction : hullWrite.instructions) {
                    if (instruction instanceof JumpInsnNode jump && jump.getOpcode() == org.objectweb.asm.Opcodes.IFNE) guard = index;
                    index++;
                }
                if (guard < 0 || guard >= call(hullWrite,"setHealth")) throw new AssertionError("Hull write must be conditional");
                for(String setter:List.of("setLeftWheelHealth","setRightWheelHealth","setMainEngineHealth","setSubEngineHealth","setTurretHealth")) {
                    verifyCall(node,setter,"wok$clampPartHealth");
                    int damage = call(hurt,setter);
                    if (damage <= part || damage >= hull) throw new AssertionError("Hull isolation must follow " + setter);
                }
                if (fcp) {
                    MethodNode fcpDamage = find(node,"fcp$squadDamage");
                    int nativeCompute = call(fcpDamage,"compute"), fcpArmor = call(fcpDamage,"damage");
                    if (nativeCompute < 0 || nativeCompute >= fcpArmor) {
                        throw new AssertionError("Global capture must run before FCP post-processing, including when FCP returns zero");
                    }
                }
            }
            if (name.endsWith(".DamageModifier")) {
                ClassNode node = new ClassNode();
                new ClassReader(result).accept(node, 0);
                MethodNode compute = find(node,"compute");
                int customCalls = 0, returnCaptures = 0;
                for (AbstractInsnNode instruction : compute.instructions) {
                    if (instruction instanceof MethodInsnNode invocation) {
                        if (invocation.name.contains("wok$captureBeforeCustom")) customCalls++;
                        if (invocation.name.contains("wok$captureWithoutCustom")) returnCaptures++;
                    }
                }
                MethodNode capture = find(node,"wok$captureBeforeCustom");
                int beforeCustom = call(capture,"wok$captureGlobalDamage");
                if (customCalls != 2 || returnCaptures != 3 || beforeCustom < 0 || beforeCustom >= call(capture,"compute")
                        || call(find(node,"matchResult"),"wok$capture") >= 0) {
                    throw new AssertionError("Capture both CUSTOM sites and all returns without modifying SBW's analyzer");
                }
            }
            if(name.endsWith(".RepairToolItem")) {
                ClassNode node=new ClassNode();new ClassReader(result).accept(node,0);
                verifyCall(node,"onRayHitEntity","wok$repairComponents");
                MethodNode repair=node.methods.stream().filter(m->m.name.contains("wok$repairComponents")).findFirst().orElseThrow();
                int enabled=call(repair,"enabled"), hit=call(repair,"getHitPos");
                int parts=call(repair,"repair"), fallback=call(repair,"heal");
                if(enabled<0 || !(enabled<hit && hit<parts && parts<fallback))
                    throw new AssertionError("Enabled torch repairs parts only; native healing remains in the disabled fallback");
            }
            if(name.endsWith("balance.VehicleArmor")) {
                ClassNode node=new ClassNode();new ClassReader(result).accept(node,0);
                MethodNode damage=node.methods.stream().filter(m->m.name.equals("damage")).findFirst().orElseThrow();
                int hook=call(damage,"wok$keepSbwDamage"), fcpLogic=call(damage,"squadDamage");
                if(hook<0 || hook>=fcpLogic)throw new AssertionError("FCP bypass must run before FCP damage");
                MethodNode nativeResult=node.methods.stream().filter(m->m.name.contains("wok$keepSbwDamage")).findFirst().orElseThrow();
                if(call(nativeResult,"wok$usesNativeDamage")<0 || call(nativeResult,"setReturnValue")<0)
                    throw new AssertionError("FCP bypass must be conditional and return native damage");
            }
            if(name.endsWith(".VehicleEffectUtils")) {
                ClassNode node=new ClassNode();new ClassReader(result).accept(node,0);
                verifyCall(node,"handlePartHealth","wok$keepFailureUntilFull");
                verifyCall(node,"handlePartHealth","wok$oneFailurePerLowHullPeriod");
            }
            Path out=Path.of(args[0],name.replace('.','/')+".class");Files.createDirectories(out.getParent());Files.write(out,result);
        }
        if(OfflineMixinService.APPLIED.size()!=(fcp?10:8))throw new AssertionError("Applied mixins: "+OfflineMixinService.APPLIED);
        System.out.println("PASS: armor gate, global damage capture, hull calculation, movement and turret lock, component break cue, blowtorch repair and ammunition capture ("+env.getSide()+", "+(fcp?"FCP conditional bypass verified":"without FCP")+").");
        System.out.println("NOTE: offline transformation verifies injection validity, not a running Forge game or gameplay balance.");
    }

    private static void verifyCall(ClassNode node,String entry,String hook) {
        MethodNode method=node.methods.stream().filter(m->m.name.equals(entry)).findFirst().orElseThrow();
        if(call(method,hook)<0)throw new AssertionError(entry+" must call "+hook);
    }

    private static MethodNode find(ClassNode node, String name) {
        return node.methods.stream().filter(method -> method.name.contains(name)).findFirst().orElseThrow();
    }

    private static int call(MethodNode method,String name) {
        int index=0;
        for(AbstractInsnNode instruction:method.instructions) {
            if(instruction instanceof MethodInsnNode call && call.name.contains(name)) return index;
            index++;
        }
        return -1;
    }
}
