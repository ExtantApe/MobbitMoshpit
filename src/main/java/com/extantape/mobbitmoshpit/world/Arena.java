package com.extantape.mobbitmoshpit.world;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.structure.Structure;

/**
 * The hidden arena world: empty, always day, no mobs of its own, adventure rules. Each match gets its own room, 256
 * blocks from the next, placed from an admin's saved structure design (a structure block saved as
 * {@code mobbitmoshpit:<name>}) or, with none, a plain fenced ring. The room is cleared when the match ends.
 *
 * <p>Every room is laid out the same way around its center: the two squads face each other along the x axis, at
 * 5 blocks either side, and the players watch from 9 blocks either side. A design needs open floor along that line
 * at its own floor level, one block above its bottom layer.
 */
public final class Arena {
    public static final int SPACING = Rooms.SPACING, ROOM = 31, Y = 64, SQUAD = 5, WATCH = 9;
    public static final String NAMESPACE = "mobbitmoshpit";
    private final Logger log;
    private final String name;
    private World world;
    private final Rooms rooms = new Rooms(Rooms.CAPACITY);

    public Arena(String name, Logger log) {
        this.name = name;
        this.log = log;
    }

    /** Loads the arena world, making it the first time. */
    public World open() {
        World w = Bukkit.getWorld(name);
        if (w == null) {
            w = new WorldCreator(name).generator(new Empty()).generateStructures(false).createWorld();
        }
        if (w == null) throw new IllegalStateException("couldn't create the arena world " + name);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.BLOCK_DROPS, false);
        w.setGameRule(GameRules.ENTITY_DROPS, false);
        w.setGameRule(GameRules.MOB_DROPS, false);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.FIRE_DAMAGE, false);
        w.setGameRule(GameRules.DROWNING_DAMAGE, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.PVP, false);
        // Nobody heals in the room either (they can't be hurt), so everyone goes home with exactly the health they had.
        w.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        // Easy, not peaceful: peaceful removes hostile mobs, and skeleton and creeper Mobbits fight here as stand-ins.
        // Nothing can hurt a player in the arena anyway (Guard cancels all player damage there), and mobs never spawn.
        w.setDifficulty(Difficulty.EASY);
        w.setTime(6000);
        w.setStorm(false);
        w.setAutoSave(false);
        w.setSpawnLocation(0, Y + 1, 0);
        // Nothing from an earlier run stays: no stray mobs, and every room slot is cleared when it's used next.
        for (Entity e : w.getEntities()) if (!(e instanceof Player)) e.remove();
        world = w;
        return w;
    }

    public World world() {
        return world;
    }

    public boolean is(World w) {
        return w != null && w.getName().equals(name);
    }

    /** The saved designs, by name, sorted. Each is a structure file under the mobbitmoshpit namespace. */
    public List<String> designs() {
        List<String> names = new ArrayList<>();
        File any = Bukkit.getStructureManager().getStructureFile(new NamespacedKey(NAMESPACE, "x"));
        File dir = any == null ? null : any.getParentFile();
        File[] files = dir == null ? null : dir.listFiles((d, n) -> n.endsWith(".nbt"));
        if (files != null) for (File f : files) {
            String n = f.getName().substring(0, f.getName().length() - 4);
            if (n.matches("[a-z0-9_./-]+")) names.add(n);
        }
        names.sort(null);
        return names;
    }

    /** A free room slot, or -1 when every one of the 64 is in use. */
    public int claim() {
        return rooms.claim();
    }

    public int capacity() {
        return rooms.capacity();
    }

    public Location center(int slot) {
        return new Location(world, Rooms.centerX(slot), Y + 1, Rooms.CENTER_Z);
    }

    /** True when a spot is in the arena world and inside that room's space. */
    public boolean inRoom(int slot, Location l) {
        return l != null && is(l.getWorld()) && Rooms.inside(slot, l.getX(), l.getY(), l.getZ());
    }

    /** Where a side's Mobbits stand (side 0 west, side 1 east), facing the other side. */
    public Location squad(int slot, int side) {
        Location c = center(slot).add(side == 0 ? -SQUAD : SQUAD, 0, 0);
        c.setYaw(side == 0 ? -90 : 90);
        return c;
    }

    /** Where a side's player watches from, facing the middle. */
    public Location watch(int slot, int side) {
        Location c = center(slot).add(side == 0 ? -WATCH : WATCH, 0, 0);
        c.setYaw(side == 0 ? -90 : 90);
        return c;
    }

    /** Builds the room for a slot: the design, if one is given and loads, otherwise the plain ring. */
    public String build(int slot, String design) {
        clear(slot);
        Location c = center(slot);
        if (design != null) {
            try {
                Structure s = Bukkit.getStructureManager().loadStructure(new NamespacedKey(NAMESPACE, design));
                if (s != null && s.getSize().getBlockX() <= ROOM + 2 && s.getSize().getBlockZ() <= ROOM + 2 && s.getSize().getBlockY() <= 30) {
                    Location corner = c.clone().add(-s.getSize().getBlockX() / 2.0, -1, -s.getSize().getBlockZ() / 2.0);
                    s.place(corner.getBlock().getLocation(), false, StructureRotation.NONE, Mirror.NONE, 0, 1f, new Random());
                    return design;
                }
                log.warning("Arena design " + design + " is missing or bigger than " + (ROOM + 2) + " by 30 by " + (ROOM + 2) + ", so the plain ring is used.");
            } catch (RuntimeException e) {
                log.warning("Arena design " + design + " couldn't be placed (" + e.getMessage() + "), so the plain ring is used.");
            }
        }
        ring(slot);
        return null;
    }

    /** The plain ring: a round floor with a fence around it, lanterns, and a bell on the north side. */
    private void ring(int slot) {
        Location c = center(slot);
        int cx = c.getBlockX(), cz = c.getBlockZ(), y = Y;
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 12.5) world.getBlockAt(cx + dx, y, cz + dz).setType(d <= 4.5 ? Material.POLISHED_ANDESITE : Material.SMOOTH_SANDSTONE, false);
                if (d > 11.5 && d <= 12.5) world.getBlockAt(cx + dx, y + 1, cz + dz).setType(Material.OAK_FENCE, true);
            }
        for (int[] l : new int[][]{{-8, -8}, {8, -8}, {-8, 8}, {8, 8}}) {
            world.getBlockAt(cx + l[0], y + 1, cz + l[1]).setType(Material.OAK_FENCE, true);
            world.getBlockAt(cx + l[0], y + 2, cz + l[1]).setType(Material.LANTERN, false);
        }
        world.getBlockAt(cx, y + 1, cz - 10).setType(Material.BELL, false);
    }

    /** Empties a room's space, so a slot never keeps anything from its last match. */
    public void clear(int slot) {
        Location c = center(slot);
        int cx = c.getBlockX(), cz = c.getBlockZ();
        int half = ROOM / 2 + 1;
        for (int dx = -half; dx <= half; dx++)
            for (int dz = -half; dz <= half; dz++)
                for (int y = Y - 2; y <= Y + 30; y++) {
                    var b = world.getBlockAt(cx + dx, y, cz + dz);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
    }

    /** Clears the room and frees its slot. */
    public void release(int slot) {
        if (slot < 0) return;
        for (Entity e : world.getNearbyEntities(center(slot), ROOM, 40, ROOM)) if (!(e instanceof Player)) e.remove();
        clear(slot);
        rooms.release(slot);
    }

    /** No terrain at all. */
    static final class Empty extends ChunkGenerator {
        @Override public boolean shouldGenerateNoise() { return false; }
        @Override public boolean shouldGenerateSurface() { return false; }
        @Override public boolean shouldGenerateCaves() { return false; }
        @Override public boolean shouldGenerateDecorations() { return false; }
        @Override public boolean shouldGenerateMobs() { return false; }
        @Override public boolean shouldGenerateStructures() { return false; }
        @Override public Location getFixedSpawnLocation(World w, Random r) { return new Location(w, 0.5, Y + 1, 0.5); }
    }

}
