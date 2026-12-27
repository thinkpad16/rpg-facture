package com.example.mod_template.dev;

import com.example.mod_template.command.OreDemoShowcase;
import com.example.mod_template.command.TestGroundCommand;
import com.example.mod_template.farmer.FarmerSelfTest;
import com.example.mod_template.quest.HidingProbe;
import com.example.mod_template.smith.GearDump;
import com.example.mod_template.smith.SmithSelfTest;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

/** Everything for testing on the common side; not in the released jar. */
public final class DevTools implements Runnable {

    @Override
    public void run() {
        FarmerSelfTest.init();
        SmithSelfTest.init();
        TestGroundCommand.init();
        GearDump.init();
        OreDemoShowcase.init();
        HidingProbe.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> TestGroundCommand.register(dispatcher));
    }
}
