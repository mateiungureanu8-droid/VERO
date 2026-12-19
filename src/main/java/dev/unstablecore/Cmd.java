package dev.unstablecore;

import net.minecraft.server.level.ServerLevel;

import java.util.Locale;

/** Runs a vanilla command as the server, silently. Used for summons, particles, sounds and teleports. */
public final class Cmd {
    private Cmd() {}

    public static void run(String command) {
        var server = UnstableCore.server();
        if (server == null) return;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** Runs the command in the given world (dimension). */
    public static void in(ServerLevel level, String command) {
        run("execute in " + dim(level) + " run " + command);
    }

    /** "minecraft:overworld" etc., read from the level's key. */
    public static String dim(ServerLevel level) {
        String s = level.dimension().toString(); // ResourceKey[minecraft:dimension / minecraft:overworld]
        int a = s.lastIndexOf(" / ");
        int b = s.lastIndexOf(']');
        return a >= 0 && b > a ? s.substring(a + 3, b).trim() : "minecraft:overworld";
    }

    public static String n(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
