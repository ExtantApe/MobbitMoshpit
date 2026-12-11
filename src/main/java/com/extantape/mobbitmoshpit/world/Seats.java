package com.extantape.mobbitmoshpit.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Who is in which match. A player is in one match at most, nobody fights themselves, and a match only ever lets go of
 * its own players, so a late call from a finished match can't pull someone out of their next one.
 */
public final class Seats<M> {
    private final Map<UUID, M> byPlayer = new HashMap<>();

    /** Seats both players in a match. False, seating nobody, if they're the same player or either is in a match. */
    public boolean seat(UUID a, UUID b, M match) {
        if (a.equals(b) || byPlayer.containsKey(a) || byPlayer.containsKey(b)) return false;
        byPlayer.put(a, match);
        byPlayer.put(b, match);
        return true;
    }

    public M of(UUID player) {
        return byPlayer.get(player);
    }

    /** Lets a player go, but only from the match named. */
    public void unseat(UUID player, M match) {
        byPlayer.remove(player, match);
    }
}
