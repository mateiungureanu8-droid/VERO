package dev.unstablecore.locations;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.unstablecore.Cmd;
import dev.unstablecore.Config;
import dev.unstablecore.Tasks;
import dev.unstablecore.Text;
import dev.unstablecore.UnstableCore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Named locations. Names, templates and block palettes come from config/unstablecore/locations.json.
 * Where each one actually is gets saved per world, in <world>/unstablecore_locations.json.
 */
public final class Locations {
    private Locations() {}

    public static final class Loc {
        public final String id, name, category, description, template;
        public final Map<String, String> palette;
        public String dim;
        public double x, y, z;
        public float yaw, pitch;

        Loc(String id, String name, String category, String description, String template, Map<String, String> palette) {
            this.id = id; this.name = name; this.category = category; this.description = description;
            this.template = template; this.palette = palette;
        }

        public boolean placed() { return dim != null; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Loc> LOCS = new LinkedHashMap<>();
    private static final Set<UUID> PENDING = new HashSet<>();

    public static void load() {
        LOCS.clear();
        JsonObject root = Config.load("locations.json");
        JsonObject defs = root.has("locations") ? root.getAsJsonObject("locations") : new JsonObject();
        for (Map.Entry<String, JsonElement> e : defs.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject o = e.getValue().getAsJsonObject();
            Map<String, String> pal = new HashMap<>();
            if (o.has("palette") && o.get("palette").isJsonObject()) {
                for (Map.Entry<String, JsonElement> p : o.getAsJsonObject("palette").entrySet()) pal.put(p.getKey(), p.getValue().getAsString());
            }
            String id = e.getKey().toLowerCase(Locale.ROOT);
            LOCS.put(id, new Loc(id, s(o, "name", id), s(o, "category", "Other"), s(o, "description", ""), s(o, "template", null), pal));
        }
        // positions saved in this world
        Path file = worldFile();
        if (file != null && Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonObject saved = JsonParser.parseReader(r).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : saved.entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    Loc loc = LOCS.computeIfAbsent(e.getKey(), k -> new Loc(k, s(o, "name", k), "Custom", "", null, new HashMap<>()));
                    loc.dim = s(o, "dim", "minecraft:overworld");
                    loc.x = o.get("x").getAsDouble();
                    loc.y = o.get("y").getAsDouble();
                    loc.z = o.get("z").getAsDouble();
                    loc.yaw = o.has("yaw") ? o.get("yaw").getAsFloat() : 0f;
                    loc.pitch = o.has("pitch") ? o.get("pitch").getAsFloat() : 0f;
                }
            } catch (IOException | RuntimeException ex) {
                UnstableCore.LOG.error("Couldn't read " + file + ": " + ex.getMessage());
            }
        }
    }

    private static Path worldFile() {
        var server = UnstableCore.server();
        return server == null ? null : server.getWorldPath(LevelResource.ROOT).resolve("unstablecore_locations.json");
    }

    private static void save() {
        Path file = worldFile();
        if (file == null) return;
        JsonObject out = new JsonObject();
        for (Loc l : LOCS.values()) {
            if (!l.placed()) continue;
            JsonObject o = new JsonObject();
            o.addProperty("name", l.name);
            o.addProperty("dim", l.dim);
            o.addProperty("x", round(l.x));
            o.addProperty("y", round(l.y));
            o.addProperty("z", round(l.z));
            o.addProperty("yaw", l.yaw);
            o.addProperty("pitch", l.pitch);
            out.add(l.id, o);
        }
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(out, w);
        } catch (IOException e) {
            UnstableCore.LOG.error("Couldn't save " + file + ": " + e.getMessage());
        }
    }

    private static double round(double v) { return Math.round(v * 100.0) / 100.0; }

    public static Collection<Loc> all() { return LOCS.values(); }

    public static Loc find(String q) {
        String n = norm(q);
        for (Loc l : LOCS.values()) if (norm(l.id).equals(n) || norm(l.name).equals(n)) return l;
        for (Loc l : LOCS.values()) if (norm(l.id).startsWith(n) || norm(l.name).startsWith(n)) return l;
        return null;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "").replace("-", "");
    }

    /** Saves where the player stands as this location (creates it if the id is new). */
    public static Loc set(ServerPlayer p, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        Loc loc = LOCS.computeIfAbsent(key, k -> new Loc(k, id, "Custom", "", null, new HashMap<>()));
        loc.dim = Cmd.dim((ServerLevel) p.level());
        loc.x = p.getX();
        loc.y = p.getY();
        loc.z = p.getZ();
        loc.yaw = p.getYRot();
        loc.pitch = p.getXRot();
        save();
        return loc;
    }

    public static boolean remove(String id) {
        Loc loc = find(id);
        if (loc == null || !loc.placed()) return false;
        loc.dim = null;
        save();
        return true;
    }

    public static void build(ServerPlayer p, Loc loc) {
        if (!Builder.isTemplate(loc.template)) {
            p.sendSystemMessage(Text.msg("&c" + loc.name + " has no template (arena, prison, castle, city, platform)."));
            return;
        }
        ServerLevel level = (ServerLevel) p.level();
        BlockPos origin = BlockPos.containing(p.getX(), p.getY() - 1, p.getZ());
        p.sendSystemMessage(Text.msg("&7Building &6" + loc.name + " &7(" + loc.template + ")... stand back."));
        int[] off = Builder.build(level, loc.template, origin, loc.palette,
                () -> p.sendSystemMessage(Text.msg("&aFinished &6" + loc.name + "&a. Travel with &f/locatie " + loc.id)));
        if (off == null) return;
        loc.dim = Cmd.dim(level);
        loc.x = origin.getX() + off[0] + 0.5;
        loc.y = origin.getY() + 1;
        loc.z = origin.getZ() + off[1] + 0.5;
        loc.yaw = 0f;
        loc.pitch = 0f;
        save();
    }

    public static void teleport(ServerPlayer p, Loc loc) {
        if (!loc.placed()) {
            p.sendSystemMessage(Text.msg("&e" + loc.name + " &7isn't placed yet. Stand where you want it and run &f/locatie build "
                    + loc.id + " &7or &f/locatie set " + loc.id));
            return;
        }
        int delay = Math.max(0, Config.i("locations.teleport-delay-seconds", 3));
        if (delay == 0) {
            go(p, loc);
            return;
        }
        if (!PENDING.add(p.getUUID())) {
            p.sendSystemMessage(Text.msg("&eYou're already teleporting."));
            return;
        }
        double sx = p.getX(), sy = p.getY(), sz = p.getZ();
        p.sendSystemMessage(Text.msg("&7Teleporting to &6" + loc.name + " &7in " + delay + "s. Don't move."));
        Tasks.later(delay * 20, () -> {
            if (!PENDING.remove(p.getUUID()) || p.isRemoved()) return;
            if (p.distanceToSqr(sx, sy, sz) > 1.0) {
                p.sendSystemMessage(Text.msg("&cTeleport cancelled: you moved."));
                return;
            }
            go(p, loc);
        });
    }

    private static void go(ServerPlayer p, Loc loc) {
        Cmd.run("execute in " + loc.dim + " run tp " + p.getStringUUID() + " " + Cmd.n(loc.x) + " " + Cmd.n(loc.y) + " "
                + Cmd.n(loc.z) + " " + Cmd.n(loc.yaw) + " " + Cmd.n(loc.pitch));
        p.sendSystemMessage(Text.msg("&aWelcome to &6" + loc.name + "&a."));
    }

    public static void forget(UUID player) { PENDING.remove(player); }

    private static String s(JsonObject o, String k, String def) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? def : e.getAsString();
    }
}
