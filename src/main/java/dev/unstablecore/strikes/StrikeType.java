package dev.unstablecore.strikes;

import net.minecraft.ChatFormatting;

public enum StrikeType {
    RINGS("rings", "Ring Barrage", "TNT rains down in rings around the target."),
    LANCE("lance", "Sky Lance", "A shaft of blasts from the sky down to bedrock."),
    NEEDLES("needles", "Needle Rain", "A storm of fast arrows on the target."),
    SKULLS("skulls", "Skull Volley", "Wither skulls fall on the target."),
    HOUNDS("hounds", "Hound Drop", "Wolves land and hunt the nearest enemy.");

    public final String id;
    public final String title;
    public final String description;

    StrikeType(String id, String title, String description) {
        this.id = id;
        this.title = title;
        this.description = description;
    }

    public static StrikeType byId(String id) {
        for (StrikeType t : values()) if (t.id.equalsIgnoreCase(id)) return t;
        return null;
    }

    public static StrikeType byTitle(String title) {
        for (StrikeType t : values()) if (t.title.equals(title)) return t;
        return null;
    }

    public static final ChatFormatting COLOR = ChatFormatting.GOLD;
}
