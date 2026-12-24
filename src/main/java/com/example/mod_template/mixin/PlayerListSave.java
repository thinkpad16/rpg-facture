package com.example.mod_template.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Writes one player's file now (the order board, after an exchange). */
@Mixin(PlayerList.class)
public interface PlayerListSave {

    @Invoker("save")
    void mod_template$save(ServerPlayer player);
}
