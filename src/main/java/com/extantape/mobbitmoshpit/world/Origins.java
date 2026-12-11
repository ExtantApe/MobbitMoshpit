package com.extantape.mobbitmoshpit.world;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Where each player was before a match: the exact block and facing, and their game mode. It's written to disk before
 * they leave, so a disconnect or a crash still sends them home on their next join. It's deleted only once they're back.
 * Health, hunger and items aren't saved because the arena never changes them (see {@link Guard} and {@link Arena}).
 */
public final class Origins {
    private final File folder;
    private final Logger log;

    /** Where a player was: world, exact position and facing, and game mode. */
    public record Spot(String world, double x, double y, double z, float yaw, float pitch, String gameMode) {
        static Spot of(Player p) {
            Location l = p.getLocation();
            return new Spot(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), p.getGameMode().name());
        }
    }

    public Origins(File folder, Logger log) {
        this.folder = folder;
        this.log = log;
        folder.mkdirs();
    }

    private File file(UUID id) {
        return new File(folder, id + ".yml");
    }

    /**
     * Saves where both players of a match are, or neither. If one can't be written, a spot already written in this call
     * is taken back (or the one that was there before is put back), so nobody is moved on their next join for a match
     * that never started. False means the match must not start.
     */
    public boolean saveBoth(Player a, Player b) {
        Map<UUID, Spot> both = new LinkedHashMap<>();
        both.put(a.getUniqueId(), Spot.of(a));
        both.put(b.getUniqueId(), Spot.of(b));
        return writeAll(both);
    }

    boolean writeAll(Map<UUID, Spot> spots) {
        Map<UUID, Spot> before = new LinkedHashMap<>();
        for (UUID id : spots.keySet()) before.put(id, read(id));
        List<UUID> written = new ArrayList<>();
        for (Map.Entry<UUID, Spot> e : spots.entrySet()) {
            if (!write(e.getKey(), e.getValue())) {
                for (UUID id : written) {
                    Spot old = before.get(id);
                    if (old == null) discard(id);
                    else write(id, old);
                }
                return false;
            }
            written.add(e.getKey());
        }
        return true;
    }

    /** Writes one spot through a temporary file, so a crash mid-write never leaves half a record. */
    boolean write(UUID id, Spot s) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("world", s.world());
        y.set("x", s.x());
        y.set("y", s.y());
        y.set("z", s.z());
        y.set("yaw", (double) s.yaw());
        y.set("pitch", (double) s.pitch());
        y.set("gamemode", s.gameMode());
        File tmp = new File(folder, id + ".yml.tmp");
        try {
            y.save(tmp);
            Files.move(tmp.toPath(), file(id).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            if (tmp.exists() && !tmp.delete()) log.warning("Couldn't delete " + tmp.getName() + ".");
            log.warning("Couldn't save where player " + id + " was, so the match didn't start: " + e.getMessage());
            return false;
        }
    }

    /** The saved spot, or null if there's none. */
    Spot read(UUID id) {
        File f = file(id);
        if (!f.isFile()) return null;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        return new Spot(y.getString("world", ""), y.getDouble("x"), y.getDouble("y"), y.getDouble("z"),
                (float) y.getDouble("yaw"), (float) y.getDouble("pitch"), y.getString("gamemode", "SURVIVAL"));
    }

    void discard(UUID id) {
        File f = file(id);
        if (f.isFile() && !f.delete()) log.warning("Couldn't delete " + f.getName() + ".");
    }

    public boolean has(UUID id) {
        return file(id).isFile();
    }

    /**
     * Sends the player back where they were, or to the nearest safe block if that spot isn't safe any more, and puts
     * their game mode back. Deletes the record only after the teleport worked. False when there was nothing to do.
     */
    public boolean sendHome(Player p) {
        Spot s = read(p.getUniqueId());
        if (s == null) return false;
        World w = Bukkit.getWorld(s.world());
        Location to;
        if (w == null) {
            log.warning(p.getName() + "'s world " + s.world() + " isn't loaded, so they go to the main world's spawn.");
            to = Bukkit.getWorlds().get(0).getSpawnLocation();
        } else {
            to = new Location(w, s.x(), s.y(), s.z(), s.yaw(), s.pitch());
            Location safe = safeNear(to);
            to = safe != null ? safe : w.getSpawnLocation();
        }
        GameMode mode;
        try {
            mode = GameMode.valueOf(s.gameMode());
        } catch (IllegalArgumentException e) {
            mode = GameMode.SURVIVAL;
        }
        p.setFallDistance(0);
        if (!p.teleport(to)) {
            log.warning("Couldn't send " + p.getName() + " home yet; trying again on their next join.");
            return false;
        }
        p.setGameMode(mode);
        p.setFallDistance(0);
        File f = file(p.getUniqueId());
        if (!f.delete()) log.warning("Couldn't delete " + f.getName() + " after sending " + p.getName() + " home.");
        return true;
    }

    /** The spot itself when it's safe, otherwise the nearest safe block within 8, searching outward. Null if none. */
    static Location safeNear(Location l) {
        if (safe(l.getBlock())) return l;
        World w = l.getWorld();
        int bx = l.getBlockX(), by = l.getBlockY(), bz = l.getBlockZ();
        for (int r = 1; r <= 8; r++) {
            for (int dy = -r; dy <= r; dy++)
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) != r) continue;
                        int y = by + dy;
                        if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1) continue;
                        Block b = w.getBlockAt(bx + dx, y, bz + dz);
                        if (safe(b)) return b.getLocation().add(0.5, 0, 0.5).setDirection(l.getDirection());
                    }
        }
        return null;
    }

    /** Feet and head in something passable and harmless, standing on something solid that isn't harmful. */
    static boolean safe(Block feet) {
        Block head = feet.getRelative(0, 1, 0), floor = feet.getRelative(0, -1, 0);
        return passable(feet) && passable(head) && floor.getType().isSolid() && !harmful(floor.getType());
    }

    private static boolean passable(Block b) {
        Material m = b.getType();
        return b.isPassable() && !harmful(m) && m != Material.WATER;
    }

    private static boolean harmful(Material m) {
        return switch (m) {
            case LAVA, FIRE, SOUL_FIRE, MAGMA_BLOCK, CAMPFIRE, SOUL_CAMPFIRE, CACTUS, SWEET_BERRY_BUSH, WITHER_ROSE, POWDER_SNOW, POINTED_DRIPSTONE -> true;
            default -> false;
        };
    }
}
