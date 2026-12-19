package dev.unstablecore.strikes;

import net.minecraft.ChatFormatting;

public enum StrikeType {
    NUKE("nuke", "Nuke", "A huge ring barrage: TNT splits into rings and lands on the spot."),
    STAB("stab", "Stab", "A shaft of powerful blasts from the sky down to bedrock.");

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
