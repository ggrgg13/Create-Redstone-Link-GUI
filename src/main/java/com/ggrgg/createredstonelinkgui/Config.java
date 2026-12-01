package com.ggrgg.createredstonelinkgui;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /**
     * Maximum distance in blocks a redstone link can be relocated. <b>0 disables relocating
     * entirely</b>, which is the supported way to keep the feature away from region-protection
     * mods: the move is a server-side block edit that fires no vanilla block event, so nothing
     * lets a protection plugin veto it per-block (see ROADMAP SEC-02).
     */
    public static final ModConfigSpec.IntValue MOVE_RANGE = BUILDER
            .comment("Maximum distance in blocks a redstone link can be moved.",
                     "Set to 0 to disable moving links entirely - the supported way to stop moves",
                     "inside regions protected by another mod, which cannot veto them.")
            .defineInRange("moveRange", 24, 0, 256);

    static final ModConfigSpec SPEC = BUILDER.build();

    /** @return true when relocating is enabled at all. */
    public static boolean isMoveEnabled() {
        return MOVE_RANGE.get() > 0;
    }
}