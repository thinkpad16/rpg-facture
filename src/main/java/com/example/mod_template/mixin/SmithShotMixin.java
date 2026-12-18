package com.example.mod_template.mixin;

import com.example.mod_template.smith.SmithCombat;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Snapshot each actual arrow before the weapon takes durability damage, including multishot and offhand shots. */
@Mixin(ProjectileWeaponItem.class)
abstract class SmithShotMixin {
    @ModifyExpressionValue(method = "shoot", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ProjectileWeaponItem;createProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/projectile/Projectile;"))
    private Projectile modTemplate$recordShot(Projectile projectile, ServerLevel level, LivingEntity shooter,
                                              InteractionHand hand, ItemStack weapon) {
        if (shooter instanceof ServerPlayer player && projectile instanceof AbstractArrow arrow) {
            SmithCombat.recordShot(player, arrow, weapon);
        }
        return projectile;
    }
}
