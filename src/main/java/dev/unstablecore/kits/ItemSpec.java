package dev.unstablecore.kits;

import dev.unstablecore.Reg;
import dev.unstablecore.Text;
import dev.unstablecore.UnstableCore;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * One item line from kits.json. Parts split by ';':
 *   netherite_sword*1 ; name=&6Text ; ench=sharpness:5,mending:1 ; trim=raiser:amethyst ;
 *   potion=strong_swiftness ; flight=3 ; lore=Line one|Line two
 * Unknown items or enchantments are logged and skipped.
 */
public final class ItemSpec {
    private ItemSpec() {}

    public static ItemStack parse(String spec, String where) {
        if (spec == null) return ItemStack.EMPTY;
        String s = spec.trim();
        if (s.isEmpty() || s.equals("-") || s.equalsIgnoreCase("air")) return ItemStack.EMPTY;
        String[] parts = s.split(";");
        String head = parts[0].trim();
        int amount = 1;
        int star = head.indexOf('*');
        if (star > 0) {
            try { amount = Integer.parseInt(head.substring(star + 1).trim()); }
            catch (NumberFormatException e) { warn(where, "bad amount '" + head + "'"); }
            head = head.substring(0, star).trim();
        }
        if (head.toLowerCase(Locale.ROOT).startsWith("strike_")) {
            var type = dev.unstablecore.strikes.StrikeType.byId(head.substring(7));
            if (type == null) { warn(where, "unknown strike '" + head + "'"); return ItemStack.EMPTY; }
            return dev.unstablecore.strikes.Strikes.rod(type);
        }
        Optional<Holder.Reference<Item>> item = Reg.find(Registries.ITEM, head);
        if (item.isEmpty()) {
            warn(where, "unknown item '" + head + "'");
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item.get().value());
        stack.setCount(Math.max(1, Math.min(amount, stack.getMaxStackSize())));

        for (int i = 1; i < parts.length; i++) {
            String part = parts[i].trim();
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String key = (eq < 0 ? part : part.substring(0, eq)).trim().toLowerCase(Locale.ROOT);
            String value = eq < 0 ? "" : part.substring(eq + 1).trim();
            switch (key) {
                case "name" -> stack.set(DataComponents.CUSTOM_NAME, Text.of(value));
                case "lore" -> {
                    List<Component> lines = new ArrayList<>();
                    for (String line : value.split("\\|")) lines.add(Text.of("&7" + line));
                    stack.set(DataComponents.LORE, new ItemLore(lines));
                }
                case "ench" -> {
                    for (String e : value.split(",")) {
                        String[] kv = e.trim().split(":");
                        if (kv[0].isBlank()) continue;
                        int level = 1;
                        try { if (kv.length > 1) level = Integer.parseInt(kv[1].trim()); }
                        catch (NumberFormatException x) { warn(where, "bad level '" + e + "'"); }
                        Optional<Holder.Reference<Enchantment>> ench = Reg.find(Registries.ENCHANTMENT, kv[0]);
                        if (ench.isPresent()) stack.enchant(ench.get(), level);
                        else warn(where, "unknown enchantment '" + kv[0] + "'");
                    }
                }
                case "trim" -> {
                    String[] pm = value.split(":");
                    if (pm.length != 2) { warn(where, "trim must be pattern:material"); break; }
                    Optional<Holder.Reference<TrimPattern>> pattern = Reg.find(Registries.TRIM_PATTERN, pm[0]);
                    Optional<Holder.Reference<TrimMaterial>> material = Reg.find(Registries.TRIM_MATERIAL, pm[1]);
                    if (pattern.isPresent() && material.isPresent()) {
                        stack.set(DataComponents.TRIM, new ArmorTrim(material.get(), pattern.get()));
                    } else {
                        warn(where, "unknown trim '" + value + "'");
                    }
                }
                case "potion" -> {
                    Optional<Holder.Reference<Potion>> potion = Reg.find(Registries.POTION, value);
                    if (potion.isPresent()) stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion.get()));
                    else warn(where, "unknown potion '" + value + "'");
                }
                case "banner" -> {
                    // banner=base_color|pattern:color,pattern:color,...
                    String[] bp = value.split("\\|", 2);
                    stack.set(DataComponents.BASE_COLOR, DyeColor.byName(bp[0].trim(), DyeColor.WHITE));
                    List<BannerPatternLayers.Layer> layers = new ArrayList<>();
                    if (bp.length > 1) {
                        for (String l : bp[1].split(",")) {
                            String[] pc = l.trim().split(":");
                            if (pc.length != 2) continue;
                            Optional<Holder.Reference<BannerPattern>> pat = Reg.find(Registries.BANNER_PATTERN, pc[0]);
                            if (pat.isPresent()) layers.add(new BannerPatternLayers.Layer(pat.get(), DyeColor.byName(pc[1].trim(), DyeColor.WHITE)));
                            else warn(where, "unknown banner pattern '" + pc[0] + "'");
                        }
                    }
                    stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(layers));
                }
                case "flight" -> {
                    try {
                        int f = Math.max(1, Math.min(3, Integer.parseInt(value)));
                        stack.set(DataComponents.FIREWORKS, new Fireworks(f, List.of()));
                    } catch (NumberFormatException x) {
                        warn(where, "bad flight '" + value + "'");
                    }
                }
                default -> warn(where, "unknown option '" + key + "'");
            }
        }
        return stack;
    }

    private static void warn(String where, String what) {
        UnstableCore.LOG.warn("[kits] " + where + ": " + what);
    }
}
