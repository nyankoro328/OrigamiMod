package com.nyankoro.origamimod;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private Config() {
    }

    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue ALLOW_PHOTO_PLACEMENT = SERVER
            .comment("Allow saved work photos to be made into items and placed directly. Does not affect holograms.")
            .define("placement.allowPhotoPlacement", false);
    static final ModConfigSpec SERVER_SPEC = SERVER.build();
}
