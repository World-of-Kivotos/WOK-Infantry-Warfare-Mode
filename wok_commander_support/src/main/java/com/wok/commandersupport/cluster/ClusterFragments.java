package com.wok.commandersupport.cluster;

import com.wok.commandersupport.WokCommanderSupportMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.lang.reflect.Method;
import java.util.*;

/** One bounded, distance/occlusion-aware damage pulse per target per five-tick window. */
@Mod.EventBusSubscriber(modid = WokCommanderSupportMod.MOD_ID)
public final class ClusterFragments {
    public static final String PATH = "cluster_frag";
    private static final Map<LivingEntity, Pending> PENDING = new HashMap<>();
    private static final ClassValue<Optional<Method>> ENCLOSED = new ClassValue<>() {
        @Override protected Optional<Method> computeValue(Class<?> type) {
            try { return Optional.of(type.getMethod("isEnclosed", Entity.class)); }
            catch (NoSuchMethodException e) { return Optional.empty(); }
        }
    };
    private ClusterFragments() {}
    public static ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath(WokCommanderSupportMod.MOD_ID, PATH); }
    public static DamageSource damage(ServerLevel level, Entity direct, Entity owner, String path, Vec3 point) {
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(WokCommanderSupportMod.MOD_ID, path));
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), direct, owner, point);
    }
    public static float damageAt(double distance, double exposure) {
        if (!Double.isFinite(distance) || !Double.isFinite(exposure) || distance < 0) return 0;
        return (float) (ClusterBomb.FRAGMENT_DAMAGE * Math.max(0, 1 - distance / ClusterBomb.FRAGMENT_RADIUS)
                * Math.max(0, Math.min(1, exposure)));
    }
    public static int apply(ServerLevel level, Entity source, Entity attacker, double x, double y, double z) {
        Vec3 point = new Vec3(x, y, z);
        int hits = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(point, point).inflate(ClusterBomb.FRAGMENT_RADIUS), e -> directTarget(e, x, y, z))) {
            float amount = damageAt(target.getBoundingBox().getCenter().distanceTo(point), exposure(level, source, target, point));
            if (amount <= 0) continue;
            DamageSource damage = damage(level, source, attacker, PATH, point);
            Pending old = PENDING.get(target);
            // The first burst owns attribution for this short pulse; it cannot mix dimensions.
            if (old == null) PENDING.put(target, new Pending(level, damage, amount, level.getGameTime() + ClusterBomb.DAMAGE_WINDOW_TICKS - 1));
            else old.amount = Math.min(ClusterBomb.WINDOW_DAMAGE_CAP, old.amount + amount);
            hits++;
        }
        return hits;
    }
    static boolean directTarget(LivingEntity e, double x, double y, double z) {
        return e != null && e.isAlive() && !e.isSpectator()
                && !(e instanceof Player p && p.isCreative()) && !isVehicle(e) && !enclosedPassenger(e)
                && e.getBoundingBox().getCenter().distanceToSqr(x, y, z) < ClusterBomb.FRAGMENT_RADIUS * ClusterBomb.FRAGMENT_RADIUS;
    }
    public static boolean enclosedPassenger(Entity passenger) {
        Entity child = passenger;
        for (Entity vehicle = child.getVehicle(); vehicle != null; vehicle = child.getVehicle()) {
            Optional<Method> method = ENCLOSED.get(vehicle.getClass());
            if (method.isPresent()) {
                try { if (Boolean.TRUE.equals(method.get().invoke(vehicle, child))) return true; }
                catch (ReflectiveOperationException | RuntimeException error) {
                    WokCommanderSupportMod.LOGGER.debug("Cannot resolve cluster passenger enclosure", error);
                }
            }
            child = vehicle;
        }
        return false;
    }
    static boolean isVehicle(Entity entity) { return entity != null && isVehicleType(entity.getClass()); }
    static boolean isVehicleType(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (c.getName().equals("com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity")) return true;
        }
        return false;
    }
    public static double exposure(ServerLevel level, Entity source, LivingEntity target, Vec3 point) {
        int clear = 0;
        // Three height samples: a window can expose a body part without exposing the whole target.
        for (double fraction : new double[]{0.2, 0.5, 0.85}) {
            Vec3 sample = new Vec3(target.getX(), target.getY() + target.getBbHeight() * fraction, target.getZ());
            if (level.clip(new ClipContext(point, sample, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, source == null ? target : source)).getType() == HitResult.Type.MISS) clear++;
        }
        return clear / 3.0;
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void blastInfantry(LivingAttackEvent event) {
        // Do not add a second, unoccluded SBW infantry hit on top of the fragment pulse.
        if (event.getSource().is(ResourceKey.create(Registries.DAMAGE_TYPE,
                ResourceLocation.fromNamespaceAndPath(WokCommanderSupportMod.MOD_ID, "cluster_blast")))
                && !isVehicle(event.getEntity())) event.setCanceled(true);
    }
    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Iterator<Map.Entry<LivingEntity, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Pending p = entry.getValue();
            if (p.level != level || p.due > level.getGameTime()) continue;
            LivingEntity target = entry.getKey();
            it.remove();
            if (!target.isAlive() || target.level() != level || target.isRemoved() || enclosedPassenger(target)) continue;
            // Only this custom type bypasses the cooldown via its damage tag. Never zero or
            // overwrite the entity's invulnerability timer, so unrelated damage keeps its rules.
            target.hurt(p.source, Math.min(ClusterBomb.WINDOW_DAMAGE_CAP, p.amount));
        }
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload e) { PENDING.entrySet().removeIf(p -> p.getValue().level == e.getLevel()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { PENDING.clear(); }
    private static final class Pending {
        final ServerLevel level; final DamageSource source; final long due; float amount;
        Pending(ServerLevel level, DamageSource source, float amount, long due) {
            this.level = level; this.source = source; this.amount = amount; this.due = due;
        }
    }
}
