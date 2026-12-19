package dev.unstablecore;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.unstablecore.kits.Kits;
import dev.unstablecore.locations.Locations;
import dev.unstablecore.strikes.StrikeType;
import dev.unstablecore.strikes.Strikes;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class UnstableCore implements ModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("unstablecore");
    private static MinecraftServer server;

    public static MinecraftServer server() { return server; }

    @Override
    public void onInitialize() {
        LOG.info("UnstableCore initializing");
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            reload();
            LOG.info("UnstableCore ready: {} kits, {} locations.", Kits.all().size(), Locations.all().size());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            Tasks.clear();
            server = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> Tasks.tick());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> handler.getPlayer().sendSystemMessage(
                Text.msg("&aUnstableCore is loaded. Try &f/kit list&a, &f/skyfall &aor &f/locatie list")));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> Locations.forget(handler.getPlayer().getUUID()));
        Strikes.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> commands(dispatcher));
    }

    public static void reload() {
        Config.settings = Config.load("config.json");
        Kits.load();
        Locations.load();
    }

    // ------------------------------------------------------------------ commands

    private static void commands(CommandDispatcher<CommandSourceStack> d) {
        // /kit, /kit list, /kit <name>
        d.register(literal("kit")
                .executes(UnstableCore::kitList)
                .then(literal("list").executes(UnstableCore::kitList))
                .then(argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(kitIds(), b))
                        .executes(UnstableCore::kitGive)));

        // /locatie ...
        d.register(literal("locatie")
                .executes(UnstableCore::locList)
                .then(literal("list").executes(UnstableCore::locList))
                .then(literal("set").then(argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(locIds(), b))
                        .executes(UnstableCore::locSet)))
                .then(literal("build").then(argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(locIds(), b))
                        .executes(UnstableCore::locBuild)))
                .then(literal("remove").then(argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(locIds(), b))
                        .executes(UnstableCore::locRemove)))
                .then(argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(locIds(), b))
                        .executes(UnstableCore::locTp)));

        // /skyfall, /skyfall give <type> [amount]
        d.register(literal("skyfall")
                .executes(UnstableCore::skyList)
                .then(literal("give").then(argument("type", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(strikeIds(), b))
                        .executes(c -> skyGive(c, 1))
                        .then(argument("amount", IntegerArgumentType.integer(1, 36))
                                .executes(c -> skyGive(c, IntegerArgumentType.getInteger(c, "amount")))))));

        // /unstablecore reload
        d.register(literal("unstablecore").then(literal("reload").executes(c -> {
            reload();
            ok(c, "&aReloaded: " + Kits.all().size() + " kits, " + Locations.all().size() + " locations.");
            return 1;
        })));
    }

    private static void ok(CommandContext<CommandSourceStack> c, String text) {
        Component msg = Text.msg(text);
        c.getSource().sendSuccess(() -> msg, false);
    }

    private static int fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Text.msg(text));
        return 0;
    }

    // ---- kits

    private static List<String> kitIds() {
        List<String> out = new ArrayList<>();
        for (Kits.Kit k : Kits.all()) out.add(k.id());
        return out;
    }

    private static int kitList(CommandContext<CommandSourceStack> c) {
        Map<String, List<String>> byCat = new LinkedHashMap<>();
        for (Kits.Kit k : Kits.all()) byCat.computeIfAbsent(k.category(), x -> new ArrayList<>()).add(k.id());
        ok(c, "&6" + Kits.all().size() + " kits &7- /kit <name>");
        for (Map.Entry<String, List<String>> e : byCat.entrySet()) {
            Component line = Text.of("&e" + e.getKey() + ": &f" + String.join("&7, &f", e.getValue()));
            c.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int kitGive(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(c, "name");
        Kits.Kit kit = Kits.find(name);
        if (kit == null) return fail(c, "&cNo kit called '" + name + "'. Try /kit list");
        long left = Kits.cooldownLeft(p);
        if (left > 0) return fail(c, "&eWait " + left + "s before another kit.");
        Kits.give(p, kit);
        return 1;
    }

    // ---- locations

    private static List<String> locIds() {
        List<String> out = new ArrayList<>();
        for (Locations.Loc l : Locations.all()) out.add(l.id);
        return out;
    }

    private static int locList(CommandContext<CommandSourceStack> c) {
        ok(c, "&6Locations &7(green = placed, red = not yet) - /locatie <id>");
        for (Locations.Loc l : Locations.all()) {
            Component line = Text.of((l.placed() ? "&a" : "&c") + l.id + " &7- " + l.name
                    + (l.description.isEmpty() ? "" : " &8(" + l.description + ")"));
            c.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int locTp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id");
        Locations.Loc loc = Locations.find(id);
        if (loc == null) return fail(c, "&cNo location '" + id + "'. Try /locatie list");
        Locations.teleport(p, loc);
        return 1;
    }

    private static int locSet(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Locations.Loc loc = Locations.set(p, StringArgumentType.getString(c, "id"));
        ok(c, "&aSaved &6" + loc.name + " &ahere.");
        return 1;
    }

    private static int locBuild(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id");
        Locations.Loc loc = Locations.find(id);
        if (loc == null) return fail(c, "&cNo location '" + id + "'.");
        Locations.build(p, loc);
        return 1;
    }

    private static int locRemove(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "id");
        if (!Locations.remove(id)) return fail(c, "&cNo placed location '" + id + "'.");
        ok(c, "&aCleared " + id + ".");
        return 1;
    }

    // ---- strikes

    private static List<String> strikeIds() {
        List<String> out = new ArrayList<>();
        for (StrikeType t : StrikeType.values()) out.add(t.id);
        return out;
    }

    private static int skyList(CommandContext<CommandSourceStack> c) {
        ok(c, "&6Orbital strikes &7- /skyfall give <type> [amount]");
        for (StrikeType t : StrikeType.values()) {
            Component line = Text.of("&e" + t.id + " &7- " + t.title + ": " + t.description);
            c.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int skyGive(CommandContext<CommandSourceStack> c, int amount) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "type");
        StrikeType type = StrikeType.byId(id);
        if (type == null) return fail(c, "&cUnknown strike. Pick: " + String.join(", ", strikeIds()));
        for (int i = 0; i < amount; i++) {
            ItemStack rod = Strikes.rod(type);
            if (!p.getInventory().add(rod)) p.drop(rod, false);
        }
        ok(c, "&aGave " + amount + " x " + type.title + ".");
        return 1;
    }
}
