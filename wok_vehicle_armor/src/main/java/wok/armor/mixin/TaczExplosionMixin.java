package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.tacz.guns.util.block.ProjectileExplosion;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import wok.armor.BlastSource;

@Mixin(value=ProjectileExplosion.class,remap=false)
public abstract class TaczExplosionMixin {
    @Shadow @Final private Entity owner;
    @Shadow @Final private Entity exploder;
    @Shadow @Final private double x;
    @Shadow @Final private double y;
    @Shadow @Final private double z;

    @Redirect(method="m_46061_",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/entity/Entity;m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),require=1)
    private boolean wok$blast(Entity target,DamageSource source,float amount) {
        if (target instanceof VehicleEntity && exploder instanceof Projectile)
            source=new BlastSource(source,exploder,owner,new Vec3(x,y,z));
        return target.m_6469_(source,amount);
    }
}
