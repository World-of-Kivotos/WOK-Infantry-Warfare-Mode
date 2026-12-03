package wok.armor.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.CustomExplosion;
import com.atsuishio.superbwarfare.tools.DamageHandlerKt;
import kotlin.Pair;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import wok.armor.BlastSource;

@Mixin(value=CustomExplosion.class,remap=false)
public abstract class SbwExplosionMixin {
    @Redirect(method="damageEntities$lambda$3",at=@At(value="INVOKE",
        target="Lcom/atsuishio/superbwarfare/tools/DamageHandlerKt;forceHurt(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),require=1)
    private static boolean wok$blast(Entity target,DamageSource source,float amount,
        Entity originalTarget,DamageSource originalSource,double originalAmount,CustomExplosion explosion,Pair<?,?> pair,int fireTime) {
        if (target instanceof VehicleEntity && source.m_7640_() instanceof Projectile)
            source=new BlastSource(source,source.m_7640_(),source.m_7639_(),explosion.getPosition());
        return DamageHandlerKt.forceHurt(target,source,amount);
    }
}
