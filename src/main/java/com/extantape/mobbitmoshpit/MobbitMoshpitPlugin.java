package com.extantape.mobbitmoshpit;

import com.extantape.mobbitmoshpit.world.Arena;
import com.extantape.mobbitmoshpit.world.Challenges;
import com.extantape.mobbitmoshpit.world.Guard;
import com.extantape.mobbitmoshpit.world.Match;
import com.extantape.mobbitmoshpit.world.Matches;
import com.extantape.mobbitmoshpit.world.Origins;
import com.extantape.mobbitmoshpit.world.Picker;
import com.extantape.mobbits.api.MobbitsApi;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.File;
import java.util.function.BiPredicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class MobbitMoshpitPlugin extends JavaPlugin {
    private Matches matches;
    private Challenges challenges;
    private Arena arena;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Settings.Result read = Settings.read(getConfig());
        read.problems().forEach(p -> getLogger().warning("config.yml: " + p));
        Settings settings = read.settings();
        MobbitsApi mobbits = Bukkit.getServicesManager().load(MobbitsApi.class);
        if (mobbits == null || mobbits.version() < 1) {
            getLogger().severe("Mobbits 0.14.0 or newer is needed for its API, so MobbitMoshpit is off.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        BiPredicate<Player, Player> reach = null;
        if (getServer().getPluginManager().isPluginEnabled("Posse")) {
            try {
                reach = com.extantape.mobbitmoshpit.hook.PosseReach.load();
            } catch (RuntimeException | LinkageError e) {
                getLogger().warning("Couldn't reach Posse's chat rules: " + e.getMessage());
            }
        }
        if (reach != null) getLogger().info("Challenges follow Posse's chat rules.");
        else if (settings.requirePosse()) getLogger().warning("Posse isn't here, so challenges are off (require-posse: true).");
        else getLogger().info("Posse isn't here and require-posse is false, so anyone may challenge anyone.");

        arena = new Arena(settings.arenaWorld(), getLogger());
        arena.open();
        mobbits.keepOff(settings.arenaWorld());
        matches = new Matches(this, mobbits, arena, new Origins(new File(getDataFolder(), "origins"), getLogger()), settings);
        Picker picker = new Picker(matches);
        matches.picker(picker);
        challenges = new Challenges(matches, reach);
        var pm = getServer().getPluginManager();
        pm.registerEvents(picker, this);
        pm.registerEvents(new Guard(matches, picker), this);
        pm.registerEvents(challenges, this);
        getServer().getScheduler().runTaskTimer(this, matches, 10L, 10L);
        // Anyone already online with a saved origin (a reload after a crash) goes home.
        for (Player p : Bukkit.getOnlinePlayers()) if (matches.origins().has(p.getUniqueId())) matches.sendHome(p);
        getLogger().info("Arena world " + settings.arenaWorld() + " is ready, with " + arena.designs().size() + " saved design(s).");

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, e -> e.registrar().register(
                Commands.literal("mobbitmoshpit")
                        .executes(this::help)
                        .then(Commands.literal("status").requires(s -> s.getSender().hasPermission("mobbitmoshpit.admin")).executes(this::status))
                        .then(Commands.literal("reload").requires(s -> s.getSender().hasPermission("mobbitmoshpit.admin")).executes(this::reload))
                        .then(Commands.literal("end").requires(s -> s.getSender().hasPermission("mobbitmoshpit.admin"))
                                .then(Commands.argument("player", ArgumentTypes.player()).executes(this::end)))
                        // For automated tests on a test server: the console answers a challenge in the player's place.
                        .then(Commands.literal("answer").requires(s -> s.getSender() instanceof ConsoleCommandSender)
                                .then(Commands.argument("player", ArgumentTypes.player())
                                        .then(Commands.argument("answer", StringArgumentType.word()).executes(this::answer))))
                        .build(),
                "Friendly Mobbit battles", java.util.List.of()));
    }

    @Override
    public void onDisable() {
        if (matches != null) matches.endAll();
    }

    private static void say(CommandContext<CommandSourceStack> c, String text, NamedTextColor color) {
        c.getSource().getSender().sendMessage(Component.text(text, color));
    }

    private int help(CommandContext<CommandSourceStack> c) {
        say(c, "With a Mobbit out, crouch and right-click a player to challenge.", NamedTextColor.GOLD);
        say(c, "Pick up to " + matches.settings().posseSize() + " Mobbits. Last side standing wins.", NamedTextColor.GRAY);
        say(c, "No one is hurt. Every Mobbit comes back at full health.", NamedTextColor.GRAY);
        return 1;
    }

    private int status(CommandContext<CommandSourceStack> c) {
        say(c, "Matches: " + matches.all().size() + ", challenges waiting: " + challenges.waiting() + ", designs: " + String.join(", ", arena.designs()), NamedTextColor.GOLD);
        for (Match m : matches.all()) {
            Player a = Bukkit.getPlayer(m.players[0]), b = Bukkit.getPlayer(m.players[1]);
            say(c, " room " + m.slot + ": " + (a == null ? "?" : a.getName()) + " vs " + (b == null ? "?" : b.getName()) + ", " + m.phase().name().toLowerCase()
                    + (m.design == null ? ", plain ring" : ", " + m.design), NamedTextColor.GRAY);
        }
        return 1;
    }

    private int reload(CommandContext<CommandSourceStack> c) {
        reloadConfig();
        Settings.Result read = Settings.read(getConfig());
        read.problems().forEach(p -> say(c, "config.yml: " + p, NamedTextColor.YELLOW));
        Settings next = read.settings();
        if (!next.arenaWorld().equals(matches.settings().arenaWorld())) say(c, "arena-world changes after a restart.", NamedTextColor.YELLOW);
        matches.settings(new Settings(next.requirePosse(), next.posseSize(), next.evenLevel(), next.answerSeconds(), next.pickSeconds(), next.countdownSeconds(),
                next.rainCheckSeconds(), matches.settings().arenaWorld(), next.introSound(), next.battleSound(), next.winSound(), next.loseSound()));
        say(c, "MobbitMoshpit config reloaded. require-posse changes after a restart.", NamedTextColor.GREEN);
        return 1;
    }

    private Player onePlayer(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return c.getArgument("player", PlayerSelectorArgumentResolver.class).resolve(c.getSource()).getFirst();
    }

    private int end(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Player p = onePlayer(c);
        Match m = matches.of(p);
        if (m == null) { say(c, p.getName() + " isn't in a moshpit.", NamedTextColor.GRAY); return 0; }
        matches.endNow(m);
        say(c, "Ended the moshpit; both players are home.", NamedTextColor.GREEN);
        return 1;
    }

    private int answer(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Player p = onePlayer(c);
        String a = StringArgumentType.getString(c, "answer");
        boolean ok = challenges.answer(p.getUniqueId(), a.equalsIgnoreCase("yes"));
        say(c, ok ? "Answered " + a + " for " + p.getName() + "." : p.getName() + " has no challenge waiting.", ok ? NamedTextColor.GREEN : NamedTextColor.GRAY);
        return ok ? 1 : 0;
    }
}
