package wok.armor.mixin;

import com.atsuishio.superbwarfare.data.gun.ShootParameters;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import wok.armor.DamageEngine;

@Mixin(value = GunItem.class, remap = false)
public abstract class SbwAmmoMixin {
    @Redirect(method = "shootBullet(Lcom/atsuishio/superbwarfare/data/gun/ShootParameters;)Z",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean wok$capture(ServerLevel level, Entity projectile, ShootParameters shot) {
        DamageEngine.capture(projectile, shot);
        return level.m_7967_(projectile);
    }
}
