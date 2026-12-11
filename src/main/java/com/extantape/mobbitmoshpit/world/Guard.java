package com.extantape.mobbitmoshpit.world;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Keeps the arena what the brief says it is: nobody walks or teleports in except through a match, players never take
 * damage, nothing is dropped, picked up, broken or placed, and the stand-ins in the ring never pick their own fights,
 * explode, shoot or burn. A player who leaves mid-match forfeits; anyone who comes back with a saved origin goes home.
 */
public final class Guard implements Listener {
    private final Matches matches;
    private final Picker picker;

    public Guard(Matches matches, Picker picker) {
        this.matches = matches;
        this.picker = picker;
    }

    private boolean inArena(Entity e) {
        return matches.arena().is(e.getWorld());
    }

    private boolean fighter(Entity e) {
        return e.getPersistentDataContainer().has(matches.fighterKey(), PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (matches.moving()) return;
        boolean into = matches.arena().is(e.getTo().getWorld()), from = matches.arena().is(e.getFrom().getWorld());
        if (into && !from) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Component.text("That world is only for moshpits.", NamedTextColor.GRAY));
        } else if (into) {
            Match m = matches.of(e.getPlayer());
            if (m == null ? !e.getPlayer().hasPermission("mobbitmoshpit.admin") : !matches.arena().inRoom(m.slot, e.getTo())) {
                // A player in a match stays in their own room, admin or not, so no match ever spills into another.
                e.setCancelled(true);
            }
        }
    }

    /** Nobody gets hungrier (or fuller) in the arena, so they go home exactly as fed as they came. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onFood(FoodLevelChangeEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleportOut(PlayerTeleportEvent e) {
        if (matches.arena().is(e.getFrom().getWorld()) && !matches.arena().is(e.getTo().getWorld())) e.getPlayer().setFallDistance(0);
    }

    /** Taken out of the arena by anything but MobbitMoshpit: they forfeit, and get their game mode back where they are. */
    @EventHandler
    public void onLeaveArena(PlayerChangedWorldEvent e) {
        if (!matches.arena().is(e.getFrom()) || matches.moving()) return;
        Player p = e.getPlayer();
        picker.forget(p);
        matches.forfeit(p);
        matches.sendHome(p);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (fighter(e.getEntity()) || e.getEntity() instanceof Player && inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTarget(EntityTargetEvent e) {
        if (fighter(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPrime(ExplosionPrimeEvent e) {
        if (fighter(e.getEntity()) || inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onShoot(EntityShootBowEvent e) {
        if (fighter(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCombust(EntityCombustEvent e) {
        if (fighter(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    /** No using items or blocks in the room: no food, no pearls, no buckets, no levers. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        if (inArena(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        picker.forget(e.getPlayer());
        matches.forfeit(e.getPlayer());
    }

    /** Back after a disconnect or a crash with a saved origin: home first, a moment after joining. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (matches.of(p) != null) return;
        if (matches.origins().has(p.getUniqueId())) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(matches.plugin(), () -> {
                if (p.isOnline() && matches.of(p) == null && matches.sendHome(p))
                    p.sendMessage(Component.text("Your last moshpit ended while you were away, so you're back where you started.", NamedTextColor.GRAY));
            }, 10L);
        } else if (inArena(p)) {
            matches.rescue(p); // no origin to go back to: never left standing in the room
        }
    }
}
