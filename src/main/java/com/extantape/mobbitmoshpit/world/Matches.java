package com.extantape.mobbitmoshpit.world;

import com.extantape.mobbitmoshpit.Settings;
import com.extantape.mobbitmoshpit.model.FighterSpec;
import com.extantape.mobbitmoshpit.model.Rules;
import com.extantape.mobbits.api.MobbitInfo;
import com.extantape.mobbits.api.MobbitStats;
import com.extantape.mobbits.api.MobbitsApi;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Every match running, and the trips there and back. */
public final class Matches implements Runnable {
    private final Plugin plugin;
    private final MobbitsApi mobbits;
    private final Arena arena;
    private final Origins origins;
    private final NamespacedKey fighterKey;
    private Settings settings;
    private final Seats<Match> seats = new Seats<>();
    private final List<Match> all = new ArrayList<>();
    private Picker picker;
    /** True only while MobbitMoshpit itself moves a player in or out of the arena, so the guard lets it through. */
    private boolean moving;

    public Matches(Plugin plugin, MobbitsApi mobbits, Arena arena, Origins origins, Settings settings) {
        this.plugin = plugin;
        this.mobbits = mobbits;
        this.arena = arena;
        this.origins = origins;
        this.settings = settings;
        this.fighterKey = new NamespacedKey(plugin, "fighter");
    }

    public void picker(Picker picker) {
        this.picker = picker;
    }

    public Plugin plugin() { return plugin; }
    public Arena arena() { return arena; }
    public Origins origins() { return origins; }
    public Settings settings() { return settings; }
    public void settings(Settings s) { settings = s; }
    public NamespacedKey fighterKey() { return fighterKey; }
    public MobbitsApi mobbits() { return mobbits; }
    public boolean moving() { return moving; }

    public Match of(Player p) {
        return p == null ? null : seats.of(p.getUniqueId());
    }

    public boolean busy(Player p) {
        return of(p) != null;
    }

    public Collection<Match> all() {
        return List.copyOf(all);
    }

    /** The Mobbits a player can bring, as they'd fight in this match. */
    public List<FighterSpec> fighters(Player p) {
        List<FighterSpec> list = new ArrayList<>();
        for (MobbitInfo c : mobbits.mobbits(p)) if (c.fights()) list.add(spec(c));
        return list;
    }

    FighterSpec spec(MobbitInfo c) {
        int level = settings.levelFor(c.level());
        MobbitStats st = mobbits.stats(c.species(), level);
        double base = baseHealth(c.entityType());
        return new FighterSpec(c.id(), c.species(), c.entityType(), c.name(), level, Math.max(1, Math.round(base * st.healthScale())),
                st.damage(), st.speedScale(), FighterSpec.reachFor(c.species()), FighterSpec.cooldownFor(c.species()));
    }

    /** Vanilla max health for the mobs Mobbits has; 20 for anything newer. */
    static double baseHealth(String entityType) {
        return switch (entityType) {
            case "CHICKEN" -> 4;
            case "BEE", "FOX" -> 10;
            case "AXOLOTL" -> 14;
            case "ENDERMAN" -> 40;
            case "IRON_GOLEM" -> 100;
            default -> 20;
        };
    }

    /**
     * Both said yes: a room, where each player was saved to disk, their Mobbits sent home, then a fade to the room.
     * Anything that fails before they leave stops the match and tells them; nobody moves until it's all ready.
     */
    public String start(Player a, Player b) {
        if (a.getUniqueId().equals(b.getUniqueId()) || busy(a) || busy(b)) return "One of you is busy right now.";
        // Never save a spot inside the arena as someone's way home.
        if (arena.is(a.getWorld()) || arena.is(b.getWorld())) return "One of you is busy right now.";
        int slot = arena.claim();
        if (slot < 0) {
            plugin.getLogger().info("Every arena room (" + arena.capacity() + ") is in use, so a moshpit was turned away.");
            return "Every arena room is in use. Try again in a bit.";
        }
        List<String> designs = arena.designs();
        int pick = Rules.design(designs.size(), a.getUniqueId(), b.getUniqueId(), LocalDate.now().toEpochDay());
        String design = arena.build(slot, pick < 0 ? null : designs.get(pick));
        if (!origins.saveBoth(a, b)) {
            arena.release(slot);
            return "Something went wrong getting the room ready, so the moshpit didn't start.";
        }
        Match m = new Match(this, a.getUniqueId(), b.getUniqueId(), slot, design);
        seats.seat(a.getUniqueId(), b.getUniqueId(), m); // can't fail: both were checked above, on this thread
        all.add(m);
        for (int s = 0; s < 2; s++) {
            Player p = s == 0 ? a : b;
            mobbits.sendHome(p);
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, false, false));
            int side = s;
            Bukkit.getScheduler().runTaskLater(plugin, () -> arrive(m, side), 15L);
        }
        m.pickingUntil(System.currentTimeMillis() + settings.pickSeconds() * 1000L + 1000L);
        plugin.getLogger().info("Moshpit: " + a.getName() + " and " + b.getName() + " in room " + slot + (design == null ? " (plain ring)." : " (" + design + ")."));
        return null;
    }

    private void arrive(Match m, int side) {
        Player p = m.player(side);
        if (p == null || m.phase() == Match.Phase.DONE) return;
        if (!moveTo(p, arena.watch(m.slot, side))) {
            // Something (another plugin, a vehicle) kept them from going: call it off rather than leave one side behind.
            plugin.getLogger().warning("Couldn't move " + p.getName() + " into room " + m.slot + ", so that moshpit was called off.");
            for (int s = 0; s < 2; s++) {
                Player q = m.player(s);
                if (q != null) q.sendMessage(Component.text("The moshpit couldn't start, so it's called off. Nobody wins or loses.", NamedTextColor.GRAY));
            }
            endNow(m);
            return;
        }
        p.setGameMode(GameMode.ADVENTURE);
        p.setFallDistance(0);
        music(m, "intro", p);
        if (picker != null) picker.open(p, m);
    }

    boolean moveTo(Player p, Location to) {
        moving = true;
        try {
            return p.teleport(to);
        } finally {
            moving = false;
        }
    }

    /** Sends a player home through MobbitMoshpit, so the guard lets the trip out of the arena through. */
    public boolean sendHome(Player p) {
        moving = true;
        try {
            return origins.sendHome(p);
        } finally {
            moving = false;
        }
    }

    /**
     * Someone in the arena with no match: home if an origin is saved, otherwise their respawn point (or the main world's
     * spawn) in the server's default game mode. This covers a crash after a player was sent home but before the server
     * saved where they were, which otherwise brings them back in the empty room.
     */
    public void rescue(Player p) {
        if (sendHome(p)) return;
        Location to = p.getRespawnLocation();
        if (to == null || arena.is(to.getWorld())) to = Bukkit.getWorlds().get(0).getSpawnLocation();
        Location safe = Origins.safeNear(to);
        moving = true;
        try {
            p.setFallDistance(0);
            if (!p.teleport(safe != null ? safe : to)) return;
        } finally {
            moving = false;
        }
        p.setGameMode(Bukkit.getDefaultGameMode());
        p.setFallDistance(0);
        p.sendMessage(Component.text("That moshpit room was closed, so you're back at your spawn point.", NamedTextColor.GRAY));
        plugin.getLogger().info(p.getName() + " was in the arena without a match, so they went to their spawn point.");
    }

    public void pick(Player p, List<FighterSpec> posse) {
        Match m = of(p);
        if (m != null) m.pick(m.sideOf(p.getUniqueId()), posse.subList(0, Math.min(settings.posseSize(), posse.size())));
    }

    @Override
    public void run() {
        long now = System.currentTimeMillis();
        for (Match m : List.copyOf(all)) {
            if (m.phase() == Match.Phase.PICKING && now >= m.phaseUntil()) {
                for (int s = 0; s < 2; s++) {
                    if (m.picked(s)) continue;
                    Player p = m.player(s);
                    List<FighterSpec> best = p == null ? List.of() : Rules.best(fighters(p), f -> true, FighterSpec::level, settings.posseSize());
                    if (best.isEmpty()) { m.end(1 - s); break; }
                    if (p != null) { p.closeInventory(); p.sendActionBar(Component.text("Time's up! Your strongest Mobbits are in.", NamedTextColor.YELLOW)); }
                    m.pick(s, best);
                }
            }
            m.tick(now);
            keepInRoom(m);
        }
        // Nobody stays in the arena outside a match, whatever put them there.
        World w = arena.world();
        if (w != null) for (Player p : List.copyOf(w.getPlayers())) if (of(p) == null) rescue(p);
    }

    /**
     * A player in the arena who has strayed out of their own room (walked off a design's edge, fell, or was moved by
     * something else) goes back to their watching spot, so nobody wanders into another match or falls into the void.
     */
    private void keepInRoom(Match m) {
        if (m.phase() == Match.Phase.DONE) return;
        for (int s = 0; s < 2; s++) {
            Player p = m.player(s);
            if (p == null || !arena.is(p.getWorld()) || arena.inRoom(m.slot, p.getLocation())) continue;
            p.setFallDistance(0);
            p.setVelocity(new org.bukkit.util.Vector());
            moveTo(p, arena.watch(m.slot, s));
        }
    }

    /** A player left the match (quit, or was taken out of the arena some other way): the other side wins. */
    public void forfeit(Player p) {
        Match m = of(p);
        if (m == null) return;
        int s = m.sideOf(p.getUniqueId());
        Player other = m.player(1 - s);
        if (other != null) other.sendMessage(Component.text(p.getName() + " had to go, so you win this one.", NamedTextColor.GRAY));
        if (m.phase() == Match.Phase.ENDING) return;
        m.end(1 - s);
    }

    /** The end of a match: both go home (anyone offline goes home on their next join), and the room is cleared. */
    void finish(Match m) {
        m.done();
        for (int s = 0; s < 2; s++) {
            Player p = m.player(s);
            seats.unseat(m.players[s], m);
            if (p != null && p.isOnline()) {
                p.closeInventory();
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, false, false, false));
                sendHome(p);
            }
        }
        all.remove(m);
        arena.release(m.slot);
    }

    /** Ends a match at once, for an admin or a stopping server. */
    public void endNow(Match m) {
        if (m.phase() != Match.Phase.DONE) finish(m);
    }

    public void endAll() {
        for (Match m : List.copyOf(all)) endNow(m);
    }

    /** One of the configured sounds, played only to the match's two players (or one of them). Silent when unset. */
    public void music(Match m, String which, Player... only) {
        String key = switch (which) {
            case "intro" -> settings.introSound();
            case "battle" -> settings.battleSound();
            case "win" -> settings.winSound();
            case "lose" -> settings.loseSound();
            default -> "";
        };
        if (key.isEmpty()) return;
        net.kyori.adventure.sound.Sound sound = net.kyori.adventure.sound.Sound.sound(Key.key(key), net.kyori.adventure.sound.Sound.Source.RECORD, 1f, 1f);
        Player[] to = only.length > 0 ? only : new Player[]{m.player(0), m.player(1)};
        for (Player p : to) if (p != null) { p.stopSound(net.kyori.adventure.sound.SoundStop.source(net.kyori.adventure.sound.Sound.Source.RECORD)); p.playSound(sound); }
    }
}
