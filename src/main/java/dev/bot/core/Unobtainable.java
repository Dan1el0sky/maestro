package dev.bot.core;

import java.util.Set;

/** Items that only creative mode or commands can give, so there is no point asking for them. */
public final class Unobtainable {
    private Unobtainable() {
    }

    public static final Set<String> NAMES = Set.of(
            "air", "barrier", "bedrock", "budding_amethyst", "chain_command_block", "chorus_plant",
            "command_block", "command_block_minecart", "debug_stick", "dirt_path", "end_portal_frame",
            "farmland", "frogspawn", "jigsaw", "knowledge_book", "light", "petrified_oak_slab",
            "reinforced_deepslate", "repeating_command_block", "spawner", "structure_block",
            "structure_void", "suspicious_gravel", "suspicious_sand", "test_block",
            "test_instance_block", "trial_spawner", "vault");

    public static boolean is(String item) {
        // infested blocks look like ordinary ones and give those back, never themselves
        return NAMES.contains(item) || item.endsWith("_spawn_egg") || item.startsWith("infested_");
    }
}
