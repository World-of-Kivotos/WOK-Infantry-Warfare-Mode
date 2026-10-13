package com.wok.commandersupport.cluster;
import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.commandersupport.airstrike.SuperbWarfareExplosionAdapter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
final class ClusterBursts {
    private ClusterBursts() {}
    static void burst(ServerLevel level, ClusterBombletEntity source, double x, double y, double z) {
        Vec3 point = new Vec3(x, y, z);
        Entity attacker = source.owner();
        try {
            SuperbWarfareExplosionAdapter.clusterBlast(source, attacker, point,
                    ClusterFragments.damage(level, source, attacker, "cluster_blast", point));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            WokCommanderSupportMod.LOGGER.warn("Cluster blast backend failed at {}", point, failure);
        }
        ClusterFragments.apply(level, source, attacker, x, y, z);
    }
}
