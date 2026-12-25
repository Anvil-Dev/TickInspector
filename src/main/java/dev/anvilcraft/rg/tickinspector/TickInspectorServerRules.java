package dev.anvilcraft.rg.tickinspector;

import dev.anvilcraft.rg.RollingGateCategories;
import dev.anvilcraft.rg.api.RGValidator;
import dev.anvilcraft.rg.api.Rule;
import dev.anvilcraft.rg.api.server.RGServerRules;

@RGServerRules(value = TickInspector.MOD_ID, languages = {"zh_cn", "en_us"})
public class TickInspectorServerRules {
    @Rule(
        allowed = {"ops", "true", "false", "0", "1", "2", "3", "4"},
        categories = {TickInspector.MOD_ID, RollingGateCategories.COMMAND},
        validator = RGValidator.CommandRuleValidator.class
    )
    public static String commandProfile = "ops";

    @Rule(
        allowed = {"ops", "true", "false", "0", "1", "2", "3", "4"},
        categories = {TickInspector.MOD_ID, RollingGateCategories.COMMAND},
        validator = RGValidator.CommandRuleValidator.class
    )
    public static String commandLifeTime = "ops";

    @Rule(
        allowed = {"ops", "true", "false", "0", "1", "2", "3", "4"},
        categories = {TickInspector.MOD_ID, RollingGateCategories.COMMAND},
        validator = RGValidator.CommandRuleValidator.class
    )
    public static String commandTickWarp = "ops";

    @Rule(
        allowed = {"1000", "65536", "131072", "1000000"},
        min = "1",
        max = "1000000",
        categories = {TickInspector.MOD_ID, RollingGateCategories.OPTIMIZATION}
    )
    public static int tileTickLimit = 65536;

    @Rule(categories = {TickInspector.MOD_ID, RollingGateCategories.OPTIMIZATION})
    public static boolean yeetIdleMspt = false;

    @Rule(categories = {TickInspector.MOD_ID, RollingGateCategories.CREATIVE})
    public static boolean tickFreezeDeep = false;

    @Rule(categories = {TickInspector.MOD_ID, RollingGateCategories.FEATURE})
    public static boolean syncServerMsptMetricsData = false;
}
