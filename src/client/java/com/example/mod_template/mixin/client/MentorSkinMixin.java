package com.example.mod_template.mixin.client;

import com.example.mod_template.ModTemplate;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NPCs_LD up to 1.2.0 knows the game's nine faces, a player's or one from the internet. The mentors' own lie in this mod
 * under names like {@code mod_template:entity/mentor/hordii}, which newer versions read by themselves in the same way.
 */
@Pseudo
@Mixin(targets = "net.ledok.npcsld.client.npc.NpcSkins", remap = false)
abstract class MentorSkinMixin {

    @Inject(method = "defaultTexture", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void mod_template$mentor(String name, boolean slim, CallbackInfoReturnable<ResourceLocation> cir) {
        if (name != null && name.startsWith(ModTemplate.MOD_ID + ":")) {
            ResourceLocation own = ResourceLocation.tryBuild(ModTemplate.MOD_ID,
                "textures/" + name.substring(ModTemplate.MOD_ID.length() + 1) + ".png");
            if (own != null && Minecraft.getInstance().getResourceManager().getResource(own).isPresent()) {
                cir.setReturnValue(own);
            }
        }
    }
}
