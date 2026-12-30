package com.example.mod_template.client.dev;

import com.example.mod_template.client.inspect.BrewShots;
import com.example.mod_template.client.inspect.ClaimsCheck;
import com.example.mod_template.client.alchemy.AlchemyClientCheck;
import com.example.mod_template.client.inspect.HudAuditShots;
import com.example.mod_template.client.inspect.MastersCheck;
import com.example.mod_template.client.inspect.QuestsEyeCheck;
import com.example.mod_template.client.inspect.QuestsPausedCheck;
import com.example.mod_template.client.inspect.TextureShots;
import com.example.mod_template.client.inspect.WeaponCheck;
import com.example.mod_template.client.render.FittingSheet;
import com.example.mod_template.client.render.FittingShowcase;
import com.example.mod_template.client.render.HearthShowcase;
import com.example.mod_template.client.render.TongsShowcase;
import net.fabricmc.loader.api.FabricLoader;

/** Everything for testing on the client; not in the released jar. */
public final class ClientDevTools implements Runnable {

    @Override
    public void run() {
        AlchemyClientCheck.register();
        HudAuditShots.register();
        BrewShots.register();
        MastersCheck.register();
        QuestsPausedCheck.register();
        QuestsEyeCheck.register();
        if (FabricLoader.getInstance().isModLoaded("openpartiesandclaims")) {
            ClaimsCheck.register();
        }
        TextureShots.register();
        HearthShowcase.register();
        TongsShowcase.register();
        FittingSheet.register();
        FittingShowcase.register();
        if (FabricLoader.getInstance().isModLoaded("emi")) {
            com.example.mod_template.client.compat.emi.EmiAuditShots.register();
        }
        if (FabricLoader.getInstance().isModLoaded("npcs_ld")) {
            com.example.mod_template.client.quest.npc.QuestsCheck.register();
        }
        if (FabricLoader.getInstance().isModLoaded("spell_engine") && FabricLoader.getInstance().isModLoaded("bettercombat")) {
            WeaponCheck.register();
        }
    }
}
