package dev.unstablecore.strikes;

import dev.unstablecore.Cmd;
import dev.unstablecore.Config;
import dev.unstablecore.Tasks;
import dev.unstablecore.Text;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Orbital strike rods: one-use fishing rods that call a strike where you look. */
public final class Strikes {
    private Strikes() {}

    private static final Map<UUID, Map<StrikeType, Long>> COOLDOWNS = new HashMap<>();
    private static int houndCounter = 0;

    public static ItemStack rod(StrikeType type) {
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.set(DataComponents.CUSTOM_NAME, Text.of("&6" + type.title));
        rod.set(DataComponents.LORE, new ItemLore(List.of(
                Text.of("&7" + type.description),
                Text.of("&8Cast at a block to strike it. One use."))));
        rod.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return rod;
    }

    /** A strike rod is a fishing rod with forced glint and one of our names. */
    public static StrikeType typeOf(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.FISHING_ROD)) return null;
        if (!Boolean.TRUE.equals(stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) return null;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name == null ? null : StrikeType.byTitle(name.getString());
    }

    public static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            StrikeType type = typeOf(stack);
            if (type == null) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
            cast(sp, stack, type);
            return InteractionResult.SUCCESS;
        });
    }

    private static void cast(ServerPlayer p, ItemStack stack, StrikeType type) {
        if (!Config.b("strikes.enabled", true) || !Config.b("strikes." + type.id + ".enabled", true)) {
            p.sendSystemMessage(Text.msg("&c" + type.title + " is switched off in config."));
            return;
        }
        long now = System.currentTimeMillis();
        Map<StrikeType, Long> mine = COOLDOWNS.computeIfAbsent(p.getUUID(), k -> new EnumMap<>(StrikeType.class));
        long ready = mine.getOrDefault(type, 0L);
        if (now < ready) {
            p.sendSystemMessage(Text.msg("&e" + type.title + " is recharging: " + ((ready - now + 999) / 1000) + "s."));
            return;
        }
        double range = Config.d("strikes.range", 100);
        HitResult hit = p.pick(range, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            p.sendSystemMessage(Text.msg("&eNo block in range (max " + (int) range + " blocks)."));
            return;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        double x = pos.getX() + 0.5, y = pos.getY() + 1, z = pos.getZ() + 0.5;
        if (!p.isCreative()) stack.shrink(1);
        mine.put(type, now + Config.i("strikes." + type.id + ".cooldown-seconds", 30) * 1000L);
        p.sendSystemMessage(Text.msg("&6" + type.title + " incoming!"));
        launch(p, (ServerLevel) p.level(), type, x, y, z);
    }

    public static void launch(ServerPlayer caster, ServerLevel level, StrikeType type, double x, double y, double z) {
        Cmd.in(level, "playsound minecraft:block.beacon.activate master @a " + Cmd.n(x) + " " + Cmd.n(y) + " " + Cmd.n(z) + " 4 0.6");
        int warning = Math.max(0, Config.i("strikes.warning-ticks", 30));
        int[] elapsed = {0};
        Tasks.repeat(() -> {
            if (elapsed[0] >= warning) {
                Cmd.in(level, "playsound minecraft:entity.generic.explode master @a " + Cmd.n(x) + " " + Cmd.n(y) + " " + Cmd.n(z) + " 6 0.5");
                fire(caster, level, type, x, y, z);
                return true;
            }
            if (elapsed[0] % 4 == 0) {
                for (double dy = 0; dy < 40; dy += 1.5) {
                    Cmd.in(level, "particle minecraft:end_rod " + Cmd.n(x) + " " + Cmd.n(y + dy) + " " + Cmd.n(z) + " 0.05 0.05 0.05 0 1 force");
                }
            }
            elapsed[0]++;
            return false;
        });
    }

    private static void fire(ServerPlayer caster, ServerLevel level, StrikeType type, double x, double y, double z) {
        switch (type) {
            case RINGS -> rings(caster, level, x, y, z);
            case LANCE -> lance(caster, level, x, y, z);
            case NEEDLES -> needles(level, x, y, z);
            case SKULLS -> skulls(level, x, y, z);
            case HOUNDS -> hounds(caster, level, x, y, z);
        }
    }

    // ---------------------------------------------------------------- the strikes

    private static void rings(ServerPlayer caster, ServerLevel level, double x, double y, double z) {
        int rings = Math.max(1, Config.i("strikes.rings.rings", 3));
        double gap = Math.max(1, Config.d("strikes.rings.gap", 6));
        double spacing = Math.max(1, Config.d("strikes.rings.spacing", 3));
        float power = (float) Config.d("strikes.rings.power", 4.0);
        boolean breakBlocks = Config.b("strikes.rings.break-blocks", true);
        double top = y + Config.d("strikes.rings.height", 40);

        List<double[]> points = new ArrayList<>();
        points.add(new double[]{x, z});
        for (int r = 1; r <= rings; r++) {
            double radius = r * gap;
            int n = Math.max(4, (int) Math.round(2 * Math.PI * radius / spacing));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                points.add(new double[]{x + Math.cos(a) * radius, z + Math.sin(a) * radius});
            }
        }
        List<PrimedTnt> falling = new ArrayList<>();
        Iterator<double[]> it = points.iterator();
        int perTick = Math.max(1, Config.i("strikes.max-spawns-per-tick", 25));
        Tasks.repeat(() -> {
            for (int i = 0; i < perTick && it.hasNext(); i++) {
                double[] pt = it.next();
                PrimedTnt tnt = new PrimedTnt(level, pt[0], top, pt[1], caster);
                tnt.setFuse(200);
                tnt.setDeltaMovement(0, -1.5, 0);
                level.addFreshEntity(tnt);
                falling.add(tnt);
            }
            return !it.hasNext();
        });
        // On landing, swap each TNT for an explosion of the configured power.
        int[] ticks = {0};
        Tasks.repeat(() -> {
            ticks[0]++;
            Iterator<PrimedTnt> f = falling.iterator();
            while (f.hasNext()) {
                PrimedTnt tnt = f.next();
                if (tnt.isRemoved()) { f.remove(); continue; }
                if (tnt.onGround() || tnt.isInWater() || ticks[0] > 200) {
                    double tx = tnt.getX(), ty = tnt.getY(), tz = tnt.getZ();
                    tnt.discard();
                    f.remove();
                    level.explode(caster, tx, ty, tz, power,
                            breakBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
                }
            }
            return ticks[0] > 20 && falling.isEmpty() || ticks[0] > 400;
        });
    }

    private static void lance(ServerPlayer caster, ServerLevel level, double x, double y, double z) {
        float power = (float) Config.d("strikes.lance.power", 5.0);
        double step = Math.max(1, Config.d("strikes.lance.step", 4));
        int perTick = Math.max(1, Config.i("strikes.lance.per-tick", 2));
        boolean breakBlocks = Config.b("strikes.lance.break-blocks", true);
        double[] cur = {y + 40};
        double bottom = -63;
        Tasks.repeat(() -> {
            for (int i = 0; i < perTick && cur[0] >= bottom; i++) {
                level.explode(caster, x, cur[0], z, power,
                        breakBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
                cur[0] -= step;
            }
            return cur[0] < bottom;
        });
    }

    private static void needles(ServerLevel level, double x, double y, double z) {
        int count = Math.max(1, Config.i("strikes.needles.count", 60));
        double radius = Config.d("strikes.needles.radius", 6);
        double damage = Config.d("strikes.needles.damage", 6.0);
        double top = y + Config.d("strikes.needles.height", 30);
        int perTick = Math.max(1, Config.i("strikes.needles.per-tick", 6));
        int[] done = {0};
        Tasks.repeat(() -> {
            for (int i = 0; i < perTick && done[0] < count; i++, done[0]++) {
                double[] p = disc(x, z, radius);
                Cmd.in(level, "summon minecraft:arrow " + Cmd.n(p[0]) + " " + Cmd.n(top) + " " + Cmd.n(p[1])
                        + " {Motion:[0.0d,-3.0d,0.0d],damage:" + Cmd.n(damage) + "d,crit:1b,pickup:0b}");
            }
            return done[0] >= count;
        });
    }

    private static void skulls(ServerLevel level, double x, double y, double z) {
        int count = Math.max(1, Config.i("strikes.skulls.count", 25));
        double radius = Config.d("strikes.skulls.radius", 7);
        double top = y + Config.d("strikes.skulls.height", 30);
        int perTick = Math.max(1, Config.i("strikes.skulls.per-tick", 3));
        int[] done = {0};
        Tasks.repeat(() -> {
            for (int i = 0; i < perTick && done[0] < count; i++, done[0]++) {
                double[] p = disc(x, z, radius);
                boolean charged = ThreadLocalRandom.current().nextInt(4) == 0;
                Cmd.in(level, "summon minecraft:wither_skull " + Cmd.n(p[0]) + " " + Cmd.n(top) + " " + Cmd.n(p[1])
                        + " {Motion:[0.0d,-1.2d,0.0d],acceleration_power:0.1d,dangerous:" + (charged ? "1b" : "0b") + "}");
            }
            return done[0] >= count;
        });
    }

    private static void hounds(ServerPlayer caster, ServerLevel level, double x, double y, double z) {
        int count = Math.max(1, Config.i("strikes.hounds.count", 6));
        int seconds = Math.max(1, Config.i("strikes.hounds.seconds", 15));
        String tag = "uc_hound_" + (houndCounter++);
        String owner = uuidArray(caster.getUUID());
        ServerPlayer prey = null;
        double best = Math.pow(Config.d("strikes.hounds.search-radius", 50), 2);
        for (ServerPlayer other : level.players()) {
            if (other == caster || other.isCreative() || other.isSpectator()) continue;
            double d = other.distanceToSqr(x, y, z);
            if (d <= best) { best = d; prey = other; }
        }
        String anger = prey == null ? "" : ",AngryAt:" + uuidArray(prey.getUUID()) + ",AngerTime:" + (seconds * 20);
        for (int i = 0; i < count; i++) {
            double[] p = disc(x, z, 2.5);
            Cmd.in(level, "summon minecraft:wolf " + Cmd.n(p[0]) + " " + Cmd.n(y + 0.2) + " " + Cmd.n(p[1])
                    + " {Tags:[\"" + tag + "\"],Owner:" + owner + anger + ",CustomName:\"Hound\"}");
        }
        Cmd.in(level, "effect give @e[tag=" + tag + "] minecraft:speed " + seconds + " 2 true");
        Cmd.in(level, "effect give @e[tag=" + tag + "] minecraft:strength " + seconds + " 1 true");
        Cmd.in(level, "particle minecraft:cloud " + Cmd.n(x) + " " + Cmd.n(y + 1) + " " + Cmd.n(z) + " 1 0.5 1 0.02 40 force");
        Tasks.later(seconds * 20, () -> {
            Cmd.in(level, "execute at @e[tag=" + tag + "] run particle minecraft:smoke ~ ~0.5 ~ 0.3 0.3 0.3 0.02 15 force");
            Cmd.in(level, "tp @e[tag=" + tag + "] ~ -200 ~");
            Cmd.in(level, "kill @e[tag=" + tag + "]");
        });
    }

    // ---------------------------------------------------------------- helpers

    private static double[] disc(double x, double z, double radius) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = r.nextDouble(0, 2 * Math.PI);
        double d = Math.sqrt(r.nextDouble()) * radius;
        return new double[]{x + Math.cos(a) * d, z + Math.sin(a) * d};
    }

    private static String uuidArray(UUID u) {
        long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }
}
