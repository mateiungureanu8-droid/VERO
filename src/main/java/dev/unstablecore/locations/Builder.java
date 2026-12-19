package dev.unstablecore.locations;

import dev.unstablecore.Config;
import dev.unstablecore.Reg;
import dev.unstablecore.Tasks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds a simple shell of a location: arena, prison, castle, city or platform, in the location's block palette.
 * Placed a few thousand blocks per tick so the game never freezes. Decorate by hand afterwards.
 */
public final class Builder {

    private record Put(int x, int y, int z, BlockState state) {}

    private final ServerLevel level;
    private final int ox, oy, oz;
    private final BlockState floor, wall, accent, roof, glass;
    private final List<Put> puts = new ArrayList<>();

    private Builder(ServerLevel level, BlockPos origin, Map<String, String> pal) {
        this.level = level;
        this.ox = origin.getX();
        this.oy = origin.getY();
        this.oz = origin.getZ();
        this.floor = block(pal.get("floor"), Blocks.STONE_BRICKS);
        this.wall = block(pal.get("wall"), Blocks.STONE_BRICKS);
        this.accent = block(pal.get("accent"), Blocks.POLISHED_ANDESITE);
        this.roof = block(pal.get("roof"), Blocks.DARK_OAK_PLANKS);
        this.glass = block(pal.get("glass"), Blocks.GLASS_PANE);
    }

    private static BlockState block(String id, Block fallback) {
        if (id == null) return fallback.defaultBlockState();
        return Reg.find(Registries.BLOCK, id).map(h -> h.value().defaultBlockState()).orElse(fallback.defaultBlockState());
    }

    public static boolean isTemplate(String t) {
        return t != null && List.of("arena", "prison", "castle", "city", "platform").contains(t.toLowerCase(Locale.ROOT));
    }

    /** Starts building; returns the offset (dx, dz) of the arrival point from the origin, or null if unknown. */
    public static int[] build(ServerLevel level, String template, BlockPos origin, Map<String, String> palette, Runnable onDone) {
        Builder b = new Builder(level, origin, palette);
        int[] spawn;
        switch (template.toLowerCase(Locale.ROOT)) {
            case "arena" -> { b.clear(26, 14); b.arena(); spawn = new int[]{0, 0}; }
            case "prison" -> { b.clear(24, 16); b.prison(); spawn = new int[]{0, 0}; }
            case "castle" -> { b.clear(26, 26); b.castle(); spawn = new int[]{0, -12}; }
            case "city" -> { b.clear(30, 12); b.city(); spawn = new int[]{0, -5}; }
            case "platform" -> { b.platform(); spawn = new int[]{0, 0}; }
            default -> { return null; }
        }
        b.run(Math.max(200, Config.i("locations.build-blocks-per-tick", 4000)), onDone);
        return spawn;
    }

    // ---------------------------------------------------------------- primitives

    private void put(int x, int y, int z, BlockState s) { puts.add(new Put(ox + x, oy + y, oz + z, s)); }

    private void box(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) put(x, y, z, s);
    }

    private void walls(int x1, int z1, int x2, int z2, int y1, int y2, BlockState s) {
        box(x1, y1, z1, x2, y2, z1, s);
        box(x1, y1, z2, x2, y2, z2, s);
        box(x1, y1, z1, x1, y2, z2, s);
        box(x2, y1, z1, x2, y2, z2, s);
    }

    private void crenels(int x1, int z1, int x2, int z2, int y, BlockState s) {
        for (int x = x1; x <= x2; x += 2) { put(x, y, z1, s); put(x, y, z2, s); }
        for (int z = z1; z <= z2; z += 2) { put(x1, y, z, s); put(x2, y, z, s); }
    }

    private void tower(int cx, int cz, int r, int h) {
        for (int y = 0; y <= h; y++)
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++) {
                    double d = Math.sqrt(x * x + z * z);
                    if (d <= r + 0.5 && d > r - 0.7) put(cx + x, y, cz + z, y % 6 == 3 && (x == 0 || z == 0) ? glass : wall);
                    else if (d <= r - 0.7 && (y == 0 || y == h)) put(cx + x, y, cz + z, floor);
                }
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= r + 0.5 && d > r - 0.7 && ((x + z) & 1) == 0) put(cx + x, h + 1, cz + z, accent);
            }
    }

    private void clear(int half, int height) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int x = -half; x <= half; x++)
            for (int z = -half; z <= half; z++) {
                put(x, 0, z, floor);
                for (int y = 1; y <= height; y++) put(x, y, z, air);
            }
    }

    // ---------------------------------------------------------------- templates

    private void arena() {
        int r = 24;
        for (int x = -r - 1; x <= r + 1; x++)
            for (int z = -r - 1; z <= r + 1; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= r) put(x, 0, z, ((Math.floorDiv(x, 4) + Math.floorDiv(z, 4)) & 1) == 0 ? floor : accent);
                if (d > r - 0.5 && d <= r + 1) for (int y = 1; y <= 6; y++) put(x, y, z, y == 6 ? accent : wall);
            }
        for (int[] p : new int[][]{{10, 0}, {-10, 0}, {0, 10}, {0, -10}}) box(p[0], 1, p[1], p[0] + 1, 4, p[1] + 1, wall);
    }

    private void prison() {
        int s = 22;
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        walls(-s, -s, s, s, 1, 12, wall);
        crenels(-s, -s, s, s, 13, accent);
        for (int[] c : new int[][]{{-s, -s}, {s, -s}, {-s, s}, {s, s}}) tower(c[0], c[1], 3, 16);
        for (int side : new int[]{-1, 1}) {
            int zFront = side * 6, zBack = side * 13;
            int zMin = Math.min(zFront, zBack), zMax = Math.max(zFront, zBack);
            for (int level = 0; level < 2; level++) {
                int y0 = 1 + level * 5;
                box(-16, y0 - 1, zMin, 16, y0 - 1, zMax, floor);
                for (int cell = 0; cell < 8; cell++) {
                    int x1 = -16 + cell * 4;
                    walls(x1, zMin, x1 + 4, zMax, y0, y0 + 3, wall);
                    for (int x = x1 + 1; x <= x1 + 3; x++) for (int y = y0; y <= y0 + 2; y++) put(x, y, zFront, bars);
                }
                box(-16, y0 + 4, zMin, 16, y0 + 4, zMax, roof);
            }
        }
        box(-1, 1, -s, 1, 4, -s, bars);
        box(-2, 0, -2, 2, 0, 2, accent);
    }

    private void castle() {
        int s = 24;
        BlockState air = Blocks.AIR.defaultBlockState();
        walls(-s, -s, s, s, 1, 12, wall);
        box(-s + 1, 12, -s + 1, s - 1, 12, -s + 2, floor);
        box(-s + 1, 12, s - 2, s - 1, 12, s - 1, floor);
        box(-s + 1, 12, -s + 1, -s + 2, 12, s - 1, floor);
        box(s - 2, 12, -s + 1, s - 1, 12, s - 1, floor);
        crenels(-s, -s, s, s, 13, accent);
        for (int[] c : new int[][]{{-s, -s}, {s, -s}, {-s, s}, {s, s}}) tower(c[0], c[1], 4, 20);
        box(-2, 1, -s, 2, 6, -s, air);
        walls(-7, -7, 7, 7, 1, 18, wall);
        for (int y = 6; y <= 16; y += 5) box(-6, y, -6, 6, y, 6, roof);
        crenels(-7, -7, 7, 7, 19, accent);
        box(-1, 1, -7, 1, 3, -7, air);
        for (int y = 4; y <= 16; y += 4) { put(-7, y, 0, glass); put(7, y, 0, glass); put(0, y, 7, glass); }
    }

    private void city() {
        BlockState water = Blocks.WATER.defaultBlockState();
        box(-8, 0, -8, 8, 0, 8, accent);
        box(-2, 1, -2, 2, 1, 2, wall);
        box(-1, 1, -1, 1, 1, 1, water);
        box(0, 1, 0, 0, 3, 0, wall);
        put(0, 4, 0, water);
        box(-30, 0, -2, 30, 0, 2, accent);
        box(-2, 0, -30, 2, 0, 30, accent);
        int[][] spots = {{8, 8}, {18, 8}, {8, 18}, {18, 18}};
        for (int sx : new int[]{1, -1})
            for (int sz : new int[]{1, -1})
                for (int[] p : spots) house(sx * p[0] + (sx < 0 ? -8 : 0), sz * p[1] + (sz < 0 ? -8 : 0));
    }

    private void house(int x, int z) {
        BlockState air = Blocks.AIR.defaultBlockState();
        box(x, 0, z, x + 8, 0, z + 8, floor);
        walls(x, z, x + 8, z + 8, 1, 4, wall);
        for (int i = 0; i <= 4; i++) box(x - 1 + i, 5 + i, z - 1, x + 9 - i, 5 + i, z + 9, roof);
        box(x + 4, 1, z, x + 4, 2, z, air);
        put(x + 2, 2, z, glass);
        put(x + 6, 2, z, glass);
        put(x, 2, z + 4, glass);
        put(x + 8, 2, z + 4, glass);
    }

    private void platform() {
        for (int x = -8; x <= 8; x++)
            for (int z = -8; z <= 8; z++) {
                if (x * x + z * z > 72) continue;
                put(x, 0, z, ((x + z) & 1) == 0 ? floor : accent);
                put(x, -1, z, wall);
            }
        put(0, 0, 0, Blocks.GLOWSTONE.defaultBlockState());
    }

    // ---------------------------------------------------------------- placement

    private void run(int perTick, Runnable onDone) {
        int[] i = {0};
        Tasks.repeat(() -> {
            int end = Math.min(puts.size(), i[0] + perTick);
            for (; i[0] < end; i[0]++) {
                Put p = puts.get(i[0]);
                level.setBlock(new BlockPos(p.x(), p.y(), p.z()), p.state(), 2);
            }
            if (i[0] >= puts.size()) {
                if (onDone != null) onDone.run();
                return true;
            }
            return false;
        });
    }
}
