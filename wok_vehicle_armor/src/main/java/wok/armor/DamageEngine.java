package wok.armor;

import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModItems;
import com.atsuishio.superbwarfare.tools.OBB;
import com.tacz.guns.entity.EntityKineticBullet;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.*;
import java.lang.Math;
import java.util.*;

public final class DamageEngine {
    public record Hit(OBB box, RayMath.Entry entry, double cosine) {}
    public record Decision(boolean penetrated, OBB.Part taczPart) {}
    public record HullDirection(String face, double multiplier) {}
    private static final String VEHICLE = "wok_armor_firing_vehicle";
    private static final String AMMO = "wok_armor_firing_ammo";

    public static void capture(Entity projectile, ShootParameters shot) {
        if (!(projectile instanceof Projectile) || !shot.data.stack.m_150930_(ModItems.VEHICLE_GUN.get())) return;
        VehicleEntity vehicle = shot.ammoSupplier instanceof VehicleEntity supplier ? supplier : null;
        for (Entity rider = shot.shooter; vehicle == null && rider != null; rider = rider.m_20202_()) {
            if (rider instanceof VehicleEntity mount && mount.getGunDataMap().containsValue(shot.data)) vehicle = mount;
        }
        if (vehicle == null) return;
        String ammo = shot.data.selectedAmmoConsumer().getAmmo();
        if (ammo == null || ammo.isBlank()) return;
        projectile.getPersistentData().m_128359_(VEHICLE, id(vehicle));
        projectile.getPersistentData().m_128359_(AMMO, ammo.trim());
    }
    public static String id(Entity e) { return Objects.toString(ForgeRegistries.ENTITY_TYPES.getKey(e.m_6095_()), ""); }
    private static List<Hit> trace(VehicleEntity vehicle, Vec3 anchor, Vec3 direction, boolean blast) {
        Vector3d d=new Vector3d(direction.f_82479_,direction.f_82480_,direction.f_82481_).normalize();
        Vector3d center=new Vector3d(vehicle.m_20185_(),vehicle.m_20188_(),vehicle.m_20189_());
        double radius=8;
        for (OBB b:vehicle.getOBBs()) radius=Math.max(radius,b.center.distance(center)+b.extents().length());
        // Project the vehicle centre onto the actual flight line. Works for high-speed bullets
        // whose current position is still far before the impact point.
        Vector3d start=new Vector3d(anchor.f_82479_,anchor.f_82480_,anchor.f_82481_);
        if (!blast) {
            double along=new Vector3d(center).sub(start).dot(d);
            start.fma(along-radius-1,d);
        }
        double limit=blast ? start.distance(center)+radius+1 : 2*radius+2;
        List<Hit> hits=new ArrayList<>();
        for (OBB b:vehicle.getOBBs()) {
            if (b.part==OBB.Part.COLLISION || b.part==OBB.Part.INTERACTIVE || b.part==OBB.Part.EMPTY) continue;
            Vector3d local=b.rotation().transformInverse(new Vector3d(start).sub(b.center));
            Vector3d ld=b.rotation().transformInverse(new Vector3d(d));
            RayMath.Entry r=RayMath.intersect(new double[]{local.x,local.y,local.z},
                new double[]{ld.x,ld.y,ld.z},new double[]{b.extents().x,b.extents().y,b.extents().z},limit);
            if (r!=null) hits.add(new Hit(b,r,Math.abs(r.axis()==0?ld.x:r.axis()==1?ld.y:ld.z)));
        }
        hits.sort(Comparator.comparingDouble(h->h.entry.t()));
        return hits;
    }
    public static Decision evaluate(VehicleEntity v, DamageSource source, float raw) {
        if (v.m_9236_().f_46443_ || !(source.m_7640_() instanceof Projectile projectile)) return null;
        Profiles p = WokArmor.profiles(v.m_20194_());
        if (p == null || !p.enabled) return null;
        Profiles.Vehicle profile=p.vehicles.get(id(v));
        if (profile==null || !Float.isFinite(raw) || raw<0) return null;
        Profiles.Ammo ammo;
        String rule;
        boolean tacz = projectile instanceof EntityKineticBullet;
        if (projectile instanceof EntityKineticBullet bullet) {
            String gun = Objects.toString(bullet.getGunId(), "");
            String round = Objects.toString(bullet.getAmmoId(), "");
            ammo = p.taczRule(gun, round);
            rule = p.taczGuns.containsKey(gun) ? "TaCZ gun " + gun : "TaCZ ammo " + round;
        } else {
            String vehicle = projectile.getPersistentData().m_128461_(VEHICLE);
            String round = projectile.getPersistentData().m_128461_(AMMO);
            ammo = p.sbwRule(vehicle, round);
            rule = vehicle + " / " + round;
        }
        if (ammo == null) return null;
        String type=damageTypeId(source);
        boolean blast=isBlast(source, type);
        Vec3 direction=projectile.m_20184_(), anchor=projectile.m_20182_();
        if (blast) {
            Vec3 location=source.m_7270_(); if(location!=null) anchor=location;
            direction=v.m_20191_().m_82399_().m_82546_(anchor);
        }
        if (direction.m_82556_()<1e-10) return null;
        List<Hit> hits=trace(v,anchor,direction,blast);
        if (hits.isEmpty()) return null;
        Hit plate=hits.get(0);
        double thickness = thickness(profile, ammo.type(), plate.box.part, plate.entry);
        double effective=RayMath.effective(thickness,plate.cosine,ammo.angleEffect(),ammo.maxEffectiveMultiplier());
        double pen = ammo.penetration(blast);
        boolean passed=RayMath.penetrates(pen,effective);
        OBB.Part part = passed && tacz ? taczPart(hits, blast) : null;
        if (p.debug && raw>0) WokArmor.LOG.info("vehicle={} rule={} ammoType={} source={} plate={} face={}:{} thickness={} effective={} penetration={} passed={} taczPart={}",
            id(v),rule,ammo.type(),type,plate.box.part,plate.entry.axis(),plate.entry.sign(),thickness,effective,pen,passed,part);
        return new Decision(passed, part);
    }

    public static boolean isBlast(DamageSource source) {
        return source.m_269533_(DamageTypeTags.f_268415_) || isBlast(source, damageTypeId(source));
    }

    public static HullDirection hullDirection(VehicleEntity vehicle, DamageSource source) {
        if (vehicle.m_9236_().f_46443_ || !(source.m_7640_() instanceof Projectile projectile)) return null;
        Profiles profiles = WokArmor.profiles(vehicle.m_20194_());
        if (profiles == null || !profiles.enabled) return null;
        Profiles.Vehicle profile = profiles.vehicles.get(id(vehicle));
        if (profile == null || profile.damageMultipliers() == null) return null;

        Vec3 direction = projectile.m_20184_();
        if (isBlast(source)) {
            Vec3 center = source.m_7270_();
            if (center == null) return null;
            direction = vehicle.m_20191_().m_82399_().m_82546_(center);
        }
        return hullDirection(profile.damageMultipliers(), vehicle.getVehicleTransform(1f), direction);
    }

    static HullDirection hullDirection(Profiles.Faces multipliers, Matrix4dc hullTransform, Vec3 direction) {
        double speedSquared = direction.m_82556_();
        if (!Double.isFinite(speedSquared) || speedSquared < 1e-10) return null;
        Vector3d local = new Matrix4d(hullTransform).invert()
            .transformDirection(new Vector3d(direction.f_82479_, direction.f_82480_, direction.f_82481_));
        double x = Math.abs(local.x), y = Math.abs(local.y), z = Math.abs(local.z);
        if (!local.isFinite() || Math.max(z, Math.max(x, y)) == 0) return null;
        // Incoming velocity points away from the struck side in the hull frame.
        if (z >= x && z >= y) {
            return local.z < 0 ? new HullDirection("front", multipliers.front()) : new HullDirection("rear", multipliers.rear());
        }
        if (x >= y) {
            return local.x < 0 ? new HullDirection("left", multipliers.left()) : new HullDirection("right", multipliers.right());
        }
        return local.y < 0 ? new HullDirection("roof", multipliers.roof()) : new HullDirection("bottom", multipliers.bottom());
    }

    public static float scaleHullDamage(float globalDamage, float limit, double multiplier) {
        if (globalDamage <= 0 || multiplier == 0) return 0;
        return (float) Math.min(globalDamage * multiplier, limit);
    }

    private static String damageTypeId(DamageSource source) {
        return source.m_269150_().m_203543_().map(k -> k.m_135782_().toString()).orElse("");
    }

    private static boolean isBlast(DamageSource source, String type) {
        return source instanceof BlastSource || type.contains("explosion");
    }

    public static OBB.Part unconfiguredTaczTrack(VehicleEntity vehicle, EntityKineticBullet bullet) {
        Vec3 direction = bullet.m_20184_();
        if (!(direction.m_82556_() >= 1e-10)) return null;
        List<Hit> hits = trace(vehicle, bullet.m_20182_(), direction, false);
        if (hits.isEmpty()) return null;
        OBB.Part first = hits.get(0).box.part;
        return wheel(first) ? first : null;
    }

    static OBB.Part taczPart(List<Hit> hits, boolean blast) {
        if (blast) return OBB.Part.BODY;
        OBB.Part first = hits.get(0).box.part;
        if (first != OBB.Part.BODY) return first;
        // A track behind the hull is not a direct track hit. Keep interior turret and engine hits.
        for (Hit hit : hits) {
            OBB.Part part = hit.box.part;
            if (wheel(part)) break;
            if (part == OBB.Part.TURRET || part == OBB.Part.MAIN_ENGINE || part == OBB.Part.SUB_ENGINE) return part;
        }
        return OBB.Part.BODY;
    }
    static double thickness(Profiles.Vehicle profile, Profiles.RoundType type, OBB.Part part, RayMath.Entry entry) {
        Profiles.Armor armor = profile.armor(type);
        if (wheel(part)) return armor.trackArmorMm();
        Profiles.Faces faces = part == OBB.Part.TURRET ? armor.turret() : armor.hull();
        return faces.get(entry.axis(), entry.sign());
    }
    public static boolean wheel(OBB.Part part) { return part==OBB.Part.WHEEL_LEFT || part==OBB.Part.WHEEL_RIGHT; }
    private DamageEngine() {}
}
