package dev.unstablecore.maps;

import dev.unstablecore.Config;
import dev.unstablecore.UnstableCore;
import dev.unstablecore.locations.Locations;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Downloaded maps, each in its own far-away world (dimension unstablecore:<id>).
 * Put a map's world folder (the one with level.dat and region/) in .minecraft/config/unstablecore/maps/<id>/.
 * On world start it is copied in once, then /locatie <id> takes you to the map's spawn.
 */
public final class Maps {
    private Maps() {}

    /** Map slots: each has a matching dimension file in data/unstablecore/dimension/. */
    public static final Map<String, String> SLOTS = new LinkedHashMap<>();
    static {
        SLOTS.put("capital_city", "Capital City");
        SLOTS.put("mafia_city", "Mafia City");
        SLOTS.put("null_capital", "NULL Capital");
        SLOTS.put("null_end_base", "NULL End Base");
        SLOTS.put("law_hq", "LAW HQ");
        SLOTS.put("far_lands", "Far Lands");
        SLOTS.put("civil_war", "Civil War");
        SLOTS.put("tournament", "Tournament Arena");
        SLOTS.put("experience", "Unstable SMP Experience");
        SLOTS.put("map1", "Map 1");
        SLOTS.put("map2", "Map 2");
        SLOTS.put("map3", "Map 3");
    }

    private static final Map<String, int[]> SPAWNS = new LinkedHashMap<>();

    public static Path dir() { return Config.dir().resolve("maps"); }

    /** Copies any new maps into this world. Runs before the world loads. */
    public static void install(MinecraftServer server) {
        SPAWNS.clear();
        try {
            Files.createDirectories(dir());
            for (String id : SLOTS.keySet()) Files.createDirectories(dir().resolve(id));
        } catch (IOException e) {
            UnstableCore.LOG.error("Couldn't create maps folder: " + e.getMessage());
        }
        Path world = server.getWorldPath(LevelResource.ROOT);
        for (String id : SLOTS.keySet()) {
            Path src = findWorld(dir().resolve(id));
            if (src == null) continue;
            SPAWNS.put(id, readSpawn(src.resolve("level.dat")));
            Path dst = world.resolve("dimensions").resolve("unstablecore").resolve(id);
            if (Files.exists(dst.resolve("region"))) continue; // already copied into this world
            try {
                for (String sub : new String[]{"region", "entities", "poi", "data"}) copyTree(src.resolve(sub), dst.resolve(sub));
                UnstableCore.LOG.info("UnstableCore: copied map '" + id + "' into this world.");
            } catch (IOException e) {
                UnstableCore.LOG.error("Couldn't copy map " + id + ": " + e.getMessage());
            }
        }
    }

    /** Adds every installed map as a location. */
    public static void addLocations() {
        for (Map.Entry<String, int[]> e : SPAWNS.entrySet()) {
            int[] s = e.getValue();
            Locations.addMap(e.getKey(), SLOTS.get(e.getKey()), "unstablecore:" + e.getKey(), s[0] + 0.5, s[1], s[2] + 0.5);
        }
    }

    /** The folder holding level.dat: the slot itself, or one or two levels inside it (zips often nest). */
    private static Path findWorld(Path slot) {
        if (Files.exists(slot.resolve("level.dat")) && Files.isDirectory(slot.resolve("region"))) return slot;
        try (Stream<Path> s = Files.walk(slot, 3)) {
            return s.filter(p -> p.getFileName().toString().equals("level.dat"))
                    .map(Path::getParent)
                    .filter(p -> Files.isDirectory(p.resolve("region")))
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static void copyTree(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from)) return;
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                Path t = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(t);
                else Files.copy(p, t, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    // ---------------------------------------------------------------- tiny level.dat reader

    /** Reads the map's spawn {x, y, z} from level.dat; {0, 100, 0} if it can't. */
    static int[] readSpawn(Path levelDat) {
        int[] out = {0, 100, 0};
        try (InputStream raw = Files.newInputStream(levelDat);
             DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            Spawn sp = new Spawn();
            int type = in.readByte();
            if (type != 10) return out;
            in.readUTF();
            readCompound(in, sp, "");
            if (sp.pos != null && sp.pos.length >= 3) return new int[]{sp.pos[0], sp.pos[1], sp.pos[2]};
            if (sp.x != null && sp.y != null && sp.z != null) return new int[]{sp.x, sp.y, sp.z};
        } catch (IOException | RuntimeException e) {
            UnstableCore.LOG.warn("Couldn't read spawn from " + levelDat + ": " + e.getMessage());
        }
        return out;
    }

    private static final class Spawn { Integer x, y, z; int[] pos; }

    private static void readCompound(DataInputStream in, Spawn sp, String path) throws IOException {
        while (true) {
            int type = in.readByte();
            if (type == 0) return;
            String name = in.readUTF();
            readPayload(in, type, sp, path + "/" + name);
        }
    }

    private static void readPayload(DataInputStream in, int type, Spawn sp, String path) throws IOException {
        switch (type) {
            case 1 -> in.readByte();
            case 2 -> in.readShort();
            case 3 -> {
                int v = in.readInt();
                if (path.equals("/Data/SpawnX")) sp.x = v;
                if (path.equals("/Data/SpawnY")) sp.y = v;
                if (path.equals("/Data/SpawnZ")) sp.z = v;
            }
            case 4 -> in.readLong();
            case 5 -> in.readFloat();
            case 6 -> in.readDouble();
            case 7 -> in.skipNBytes(in.readInt());
            case 8 -> in.readUTF();
            case 9 -> {
                int elem = in.readByte();
                int n = in.readInt();
                for (int i = 0; i < n; i++) readPayload(in, elem, sp, path + "[]");
            }
            case 10 -> readCompound(in, sp, path);
            case 11 -> {
                int n = in.readInt();
                int[] a = new int[n];
                for (int i = 0; i < n; i++) a[i] = in.readInt();
                if (path.equals("/Data/spawn/pos")) sp.pos = a;
            }
            case 12 -> in.skipNBytes(8L * in.readInt());
            default -> throw new IOException("bad NBT tag " + type);
        }
    }
}
