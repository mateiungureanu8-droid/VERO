package dev.unstablecore.kits;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.unstablecore.Config;
import dev.unstablecore.Reg;
import dev.unstablecore.Text;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Character kits from config/unstablecore/kits.json. Items are built fresh every time a kit is given. */
public final class Kits {
    private Kits() {}

    public record Kit(String id, String name, String category, String description, JsonObject data) {}

    private static final Map<String, Kit> KITS = new LinkedHashMap<>();
    private static final Map<UUID, Long> LAST = new HashMap<>();

    public static void load() {
        KITS.clear();
        JsonObject root = Config.load("kits.json");
        JsonObject kits = root.has("kits") ? root.getAsJsonObject("kits") : new JsonObject();
        for (Map.Entry<String, JsonElement> e : kits.entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject k = e.getValue().getAsJsonObject();
            String id = e.getKey().toLowerCase(Locale.ROOT);
            KITS.put(id, new Kit(id, str(k, "name", id), str(k, "category", "Other"), str(k, "description", ""), k));
        }
    }

    public static Collection<Kit> all() { return KITS.values(); }

    public static Kit find(String query) {
        String q = norm(query);
        for (Kit k : KITS.values()) if (norm(k.id()).equals(q) || norm(k.name()).equals(q)) return k;
        for (Kit k : KITS.values()) if (norm(k.id()).startsWith(q) || norm(k.name()).startsWith(q)) return k;
        return null;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "").replace("-", "");
    }

    /** Seconds before this player may take another kit. */
    public static long cooldownLeft(ServerPlayer p) {
        long cd = Config.i("kits.cooldown-seconds", 10) * 1000L;
        Long last = LAST.get(p.getUUID());
        if (last == null) return 0;
        long left = last + cd - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 999) / 1000;
    }

    public static void give(ServerPlayer p, Kit kit) {
        JsonObject k = kit.data();
        String where = "kit " + kit.id();
        Inventory inv = p.getInventory();
        if (Config.b("kits.clear-inventory", true)) {
            inv.clearContent();
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
                p.setItemSlot(slot, ItemStack.EMPTY);
            }
            p.removeAllEffects();
        }
        List<ItemStack> leftovers = new ArrayList<>();
        List<String> hotbar = list(k, "hotbar");
        for (int i = 0; i < hotbar.size() && i < 9; i++) put(inv, i, ItemSpec.parse(hotbar.get(i), where + " hotbar " + (i + 1)), leftovers);
        List<String> rest = list(k, "inventory");
        for (int i = 0; i < rest.size() && i < 27; i++) put(inv, 9 + i, ItemSpec.parse(rest.get(i), where + " inventory " + (i + 1)), leftovers);

        equip(p, EquipmentSlot.HEAD, ItemSpec.parse(str(k, "helmet", null), where + " helmet"), leftovers);
        equip(p, EquipmentSlot.CHEST, ItemSpec.parse(str(k, "chestplate", null), where + " chestplate"), leftovers);
        equip(p, EquipmentSlot.LEGS, ItemSpec.parse(str(k, "leggings", null), where + " leggings"), leftovers);
        equip(p, EquipmentSlot.FEET, ItemSpec.parse(str(k, "boots", null), where + " boots"), leftovers);
        equip(p, EquipmentSlot.OFFHAND, ItemSpec.parse(str(k, "offhand", null), where + " offhand"), leftovers);

        for (ItemStack it : leftovers) {
            if (!inv.add(it) && !it.isEmpty()) p.drop(it, false);
        }
        for (String e : list(k, "effects")) {
            String[] parts = e.trim().split(":");
            Optional<Holder.Reference<MobEffect>> effect = Reg.find(Registries.MOB_EFFECT, parts[0]);
            if (effect.isEmpty()) continue;
            int amp = 0;
            int duration = MobEffectInstance.INFINITE_DURATION;
            try {
                if (parts.length > 1) amp = Integer.parseInt(parts[1].trim());
                if (parts.length > 2) duration = Integer.parseInt(parts[2].trim()) * 20;
            } catch (NumberFormatException ignored) { }
            p.addEffect(new MobEffectInstance(effect.get(), duration, amp, false, false));
        }
        if (Config.b("kits.heal-on-kit", true)) {
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(20f);
            p.clearFire();
        }
        LAST.put(p.getUUID(), System.currentTimeMillis());
        p.sendSystemMessage(Text.msg("&aYou got the &6" + kit.name() + " &akit."));
    }

    private static void put(Inventory inv, int slot, ItemStack stack, List<ItemStack> leftovers) {
        if (stack.isEmpty()) return;
        if (inv.getItem(slot).isEmpty()) inv.setItem(slot, stack);
        else leftovers.add(stack);
    }

    private static void equip(ServerPlayer p, EquipmentSlot slot, ItemStack stack, List<ItemStack> leftovers) {
        if (stack.isEmpty()) return;
        if (p.getItemBySlot(slot).isEmpty()) p.setItemSlot(slot, stack);
        else leftovers.add(stack);
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? def : e.getAsString();
    }

    private static List<String> list(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e != null && e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (JsonElement x : a) out.add(x.isJsonNull() ? "-" : x.getAsString());
        }
        return out;
    }
}
