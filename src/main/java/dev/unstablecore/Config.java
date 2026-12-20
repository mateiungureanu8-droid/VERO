package dev.unstablecore;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Files in .minecraft/config/unstablecore/. Copied from the mod on first start, then yours to edit. */
public final class Config {
    private Config() {}

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("unstablecore");
    }

    /** Reads config/unstablecore/<name>, copying the built-in default there first if it's missing. */
    public static JsonObject load(String name) {
        Path file = dir().resolve(name);
        try {
            Files.createDirectories(dir());
            JsonObject bundled = null;
            try (InputStream in = Config.class.getResourceAsStream("/unstablecore/" + name)) {
                if (in != null) {
                    JsonElement b = JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
                    if (b.isJsonObject()) bundled = b.getAsJsonObject();
                }
            }
            boolean replace = !Files.exists(file);
            if (!replace && bundled != null) {
                // A newer mod version brings newer defaults: replace the old file (kept as .old).
                int newV = bundled.has("_version") ? bundled.get("_version").getAsInt() : 0;
                int oldV = 0;
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonElement o = JsonParser.parseReader(r);
                    if (o.isJsonObject() && o.getAsJsonObject().has("_version")) oldV = o.getAsJsonObject().get("_version").getAsInt();
                } catch (RuntimeException ignored) { }
                if (newV > oldV) {
                    Files.copy(file, dir().resolve(name + ".old"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    replace = true;
                }
            }
            if (replace && bundled != null) {
                try (InputStream in = Config.class.getResourceAsStream("/unstablecore/" + name)) {
                    Files.copy(in, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement e = JsonParser.parseReader(r);
                return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
            }
        } catch (IOException | RuntimeException e) {
            UnstableCore.LOG.error("Couldn't read " + file + ": " + e.getMessage());
            return new JsonObject();
        }
    }

    // ---- small typed getters with defaults ----
    public static JsonObject settings = new JsonObject();

    public static int i(String path, int def) {
        JsonElement e = get(path);
        try { return e == null ? def : e.getAsInt(); } catch (RuntimeException x) { return def; }
    }

    public static double d(String path, double def) {
        JsonElement e = get(path);
        try { return e == null ? def : e.getAsDouble(); } catch (RuntimeException x) { return def; }
    }

    public static boolean b(String path, boolean def) {
        JsonElement e = get(path);
        try { return e == null ? def : e.getAsBoolean(); } catch (RuntimeException x) { return def; }
    }

    private static JsonElement get(String path) {
        JsonElement cur = settings;
        for (String part : path.split("\\.")) {
            if (cur == null || !cur.isJsonObject()) return null;
            cur = cur.getAsJsonObject().get(part);
        }
        return cur;
    }
}
