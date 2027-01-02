package com.extantape.mobbitmoshpit.world;

import com.extantape.mobbitmoshpit.model.FighterSpec;
import com.extantape.mobbitmoshpit.model.Side;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/**
 * One match between two players, in its own room: they pick their Mobbits, the standoff (both lined up, the bell,
 * a countdown while nobody moves), then one Mobbit each at a time until a side runs out. The Mobbits in the ring are
 * stand-ins MobbitMoshpit spawns and removes; health is the match's own, so every Mobbit is back to full afterwards and
 * nothing about a real Mobbit changes. Players never take damage.
 */
public final class Match {
    public enum Phase { PICKING, STANDOFF, FIGHTING, ENDING, DONE }

    public final UUID id = UUID.randomUUID();
    public final UUID[] players;
    public final int slot;
    public final String design;
    private final Matches matches;
    private Phase phase = Phase.PICKING;
    private final Side[] sides = new Side[2];
    private final Mob[] mobs = new Mob[2];
    private final long[] lastHit = new long[2];
    private long phaseUntil;
    private int countdown;
    private int winner = -1;

    Match(Matches matches, UUID a, UUID b, int slot, String design) {
        this.matches = matches;
        this.players = new UUID[]{a, b};
        this.slot = slot;
        this.design = design;
    }

    public Phase phase() {
        return phase;
    }

    public int sideOf(UUID player) {
        return players[0].equals(player) ? 0 : players[1].equals(player) ? 1 : -1;
    }

    public boolean picked(int side) {
        return sides[side] != null;
    }

    Player player(int side) {
        return Bukkit.getPlayer(players[side]);
    }

    void pickingUntil(long until) {
        phaseUntil = until;
    }

    long phaseUntil() {
        return phaseUntil;
    }

    /** A side's Mobbits, in the order they'll fight. Once both have picked, the standoff begins. */
    void pick(int side, List<FighterSpec> posse) {
        if (phase != Phase.PICKING || sides[side] != null || posse.isEmpty()) return;
        sides[side] = new Side(players[side], posse);
        Player p = player(side);
        if (p != null) p.sendActionBar(Component.text("Picked. Waiting for the other side...", NamedTextColor.GRAY));
        if (sides[0] != null && sides[1] != null) standoff();
    }

    private void standoff() {
        phase = Phase.STANDOFF;
        for (int s = 0; s < 2; s++) spawn(s, true);
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            if (p == null) continue;
            p.playSound(matches.arena().center(slot), Sound.BLOCK_BELL_USE, 1f, 1f);
            Player other = player(1 - s);
            p.showTitle(Title.title(Component.text("Moshpit!", NamedTextColor.GOLD),
                    Component.text(other == null ? "" : "against " + other.getName(), NamedTextColor.GRAY)));
        }
        countdown = matches.settings().countdownSeconds();
        phaseUntil = System.currentTimeMillis() + 1000;
    }

    /** Called every half second. */
    void tick(long now) {
        switch (phase) {
            case STANDOFF -> {
                if (now < phaseUntil) return;
                if (countdown > 0) {
                    for (int s = 0; s < 2; s++) {
                        Player p = player(s);
                        if (p != null) {
                            p.showTitle(Title.title(Component.text(String.valueOf(countdown), NamedTextColor.YELLOW), Component.empty(),
                                    Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(800), java.time.Duration.ofMillis(200))));
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
                        }
                    }
                    countdown--;
                    phaseUntil = now + 1000;
                    return;
                }
                for (int s = 0; s < 2; s++) {
                    Player p = player(s);
                    if (p != null) p.showTitle(Title.title(Component.text("Tussle!", NamedTextColor.GOLD), Component.empty()));
                    if (mobs[s] != null) mobs[s].setAware(true);
                }
                matches.music(this, "battle");
                phase = Phase.FIGHTING;
            }
            case FIGHTING -> fight(now);
            case ENDING -> {
                if (now >= phaseUntil) matches.finish(this);
            }
            default -> { }
        }
    }

    private final int[] vanished = new int[2];

    private void fight(long now) {
        for (int s = 0; s < 2; s++) {
            // A stand-in the game removed (it never loses health any other way): bring it back, and after three tries
            // end the match so nobody waits in the room for a fight that can't happen.
            if (mobs[s] != null && !mobs[s].isValid()) {
                mobs[s] = null;
                if (++vanished[s] > 3) {
                    matches.plugin().getLogger().warning("Room " + slot + ": a stand-in kept vanishing, so the match ended without a winner.");
                    for (int t = 0; t < 2; t++) { Player p = player(t); if (p != null) p.sendMessage(Component.text("Moshpit called off. Nobody wins or loses.", NamedTextColor.GRAY)); }
                    matches.endNow(this);
                    return;
                }
                spawn(s, false);
            }
        }
        for (int s = 0; s < 2; s++) {
            Mob me = mobs[s], them = mobs[1 - s];
            if (me == null || them == null || !me.isValid() || !them.isValid()) continue;
            FighterSpec spec = sides[s].current();
            double d = me.getLocation().distance(them.getLocation());
            me.lookAt(them);
            boolean ranged = spec.reach() > 6;
            if (d > spec.reach() * (ranged ? 0.9 : 0.8)) me.getPathfinder().moveTo(them.getLocation(), 1.0 * spec.speedScale());
            else me.getPathfinder().stopPathfinding();
            if (d <= spec.reach() && now - lastHit[s] >= spec.cooldownMs()) {
                lastHit[s] = now;
                strike(s, spec, me, them);
                if (phase != Phase.FIGHTING) return;
            }
            // A bee in the ring never loses its sting.
            if (me instanceof Bee bee) bee.setHasStung(false);
        }
    }

    private void strike(int s, FighterSpec spec, Mob me, Mob them) {
        Location at = them.getLocation().add(0, them.getHeight() / 2, 0);
        switch (spec.species()) {
            case "skeleton" -> {
                Vector step = at.toVector().subtract(me.getEyeLocation().toVector()).normalize().multiply(0.5);
                Location p = me.getEyeLocation();
                for (int i = 0; i < 24 && p.distance(at) > 0.6; i++) { p.add(step); me.getWorld().spawnParticle(Particle.CRIT, p, 1, 0, 0, 0, 0); }
                me.getWorld().playSound(me.getLocation(), Sound.ENTITY_SKELETON_SHOOT, 0.8f, 1f);
            }
            case "creeper" -> {
                me.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
                me.getWorld().playSound(me.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.4f);
            }
            default -> me.swingMainHand();
        }
        them.playHurtAnimation(0);
        them.getWorld().playSound(them.getLocation(), Sound.ENTITY_PLAYER_ATTACK_WEAK, 0.7f, 1f);
        Vector push = them.getLocation().toVector().subtract(me.getLocation().toVector()).setY(0);
        if (push.lengthSquared() > 0.01) them.setVelocity(push.normalize().multiply(0.25).setY(0.15));
        Side target = sides[1 - s];
        boolean out = target.hit(spec.damage());
        label(1 - s);
        if (out) tuckered(1 - s);
    }

    private void tuckered(int s) {
        Mob m = mobs[s];
        if (m != null) {
            m.getWorld().spawnParticle(Particle.POOF, m.getLocation().add(0, 0.5, 0), 12, 0.3, 0.3, 0.3, 0.02);
            m.remove();
            mobs[s] = null;
        }
        Player owner = player(s);
        FighterSpec gone = sides[s].current();
        if (sides[s].next()) {
            if (owner != null) owner.sendActionBar(Component.text(gone.name() + " is tuckered out. " + sides[s].current().name() + " jumps in!", NamedTextColor.YELLOW));
            Bukkit.getScheduler().runTaskLater(matches.plugin(), () -> { if (phase == Phase.FIGHTING) spawn(s, false); }, 30L);
        } else {
            end(1 - s);
        }
    }

    /** One side ran out, or the other left: the match ends, both see how it went, and they go home a few seconds later. */
    void end(int winningSide) {
        if (phase == Phase.ENDING || phase == Phase.DONE) return;
        winner = winningSide;
        phase = Phase.ENDING;
        Player w = player(winningSide), l = player(1 - winningSide);
        matches.plugin().getLogger().info("Moshpit in room " + slot + ": " + (w == null ? "?" : w.getName()) + " won against " + (l == null ? "?" : l.getName()) + ".");
        for (Mob m : mobs) if (m != null) m.setAware(false);
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            if (p == null) continue;
            boolean won = s == winningSide;
            p.showTitle(Title.title(Component.text(won ? "You win!" : "Good tussle!", won ? NamedTextColor.GOLD : NamedTextColor.AQUA),
                    Component.text("Every Mobbit is back to full health.", NamedTextColor.GRAY)));
            matches.music(this, won ? "win" : "lose", p);
        }
        phaseUntil = System.currentTimeMillis() + 4000;
    }

    public int winner() {
        return winner;
    }

    void done() {
        phase = Phase.DONE;
        for (int s = 0; s < 2; s++) if (mobs[s] != null) { mobs[s].remove(); mobs[s] = null; }
    }

    private void spawn(int s, boolean frozen) {
        FighterSpec spec = sides[s].current();
        if (spec == null) return;
        EntityType type;
        try {
            type = EntityType.valueOf(spec.entityType());
        } catch (IllegalArgumentException e) {
            type = null;
        }
        if (type == null || type.getEntityClass() == null || !Mob.class.isAssignableFrom(type.getEntityClass())) {
            matches.plugin().getLogger().warning("Can't stage a " + spec.entityType() + ", so it sits this match out.");
            tuckered(s);
            return;
        }
        Location at = matches.arena().squad(slot, s);
        Entity e = at.getWorld().spawn(at, type.getEntityClass(), x -> {
            x.getPersistentDataContainer().set(matches.fighterKey(), PersistentDataType.STRING, id.toString());
            com.extantape.mobbitmoshpit.hook.LevelledMobsOptOut.mark(x); // before the spawn event, so LevelledMobs never levels it
            x.setPersistent(false);
            x.setSilent(false);
            if (x instanceof Mob mob) {
                mob.setRemoveWhenFarAway(false);
                mob.setAware(!frozen);
                mob.setCanPickupItems(false);
                var hp = mob.getAttribute(Attribute.MAX_HEALTH);
                if (hp != null) mob.setHealth(Math.min(mob.getHealth(), hp.getValue()));
            }
            if (x instanceof Ageable a) a.setAdult();
            x.setCustomNameVisible(true);
        });
        mobs[s] = (Mob) e;
        label(s);
        if (!frozen) e.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, e.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0);
    }

    private void label(int s) {
        Mob m = mobs[s];
        FighterSpec spec = sides[s].current();
        if (m == null || spec == null) return;
        int hp = (int) Math.ceil(sides[s].health()), max = (int) Math.ceil(spec.maxHealth());
        m.customName(Component.text(spec.name() + " · Lv " + spec.level() + " · ", NamedTextColor.WHITE)
                .append(Component.text("♥ " + hp + "/" + max, hp * 3 <= max ? NamedTextColor.RED : NamedTextColor.GREEN)));
    }

    public Side side(int s) {
        return sides[s];
    }

    /** The stand-in mob a side has in the ring right now, if any. */
    public Mob mob(int s) {
        return mobs[s];
    }
}
