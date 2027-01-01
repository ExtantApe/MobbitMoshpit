package com.extantape.mobbitmoshpit.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** The decisions that don't need a server, so they can be tested on their own. */
public final class Rules {
    private Rules() {}

    /** What a challenger needs to know, as facts; {@link #refusal} turns them into the one reason that applies. */
    public record Ask(boolean selfTarget, boolean challengerMayChallenge, boolean targetMayBeChallenged, boolean mobbitOut,
                      boolean mobbitsOnHere, boolean posseReady, boolean reachBothWays, boolean eitherBusy,
                      boolean targetHasFighters, boolean challengerHasFighters, boolean coolingDown) {}

    /**
     * For a real attempt ({@link #isAttempt}): null when the challenge may go to the other player, otherwise what the
     * challenger is told. Every unknown is a no.
     */
    public static String refusal(Ask a) {
        if (!isAttempt(a)) return "";
        if (!a.challengerMayChallenge()) return "You can't challenge anyone here.";
        if (!a.mobbitsOnHere()) return "Moshpits aren't on in this world.";
        if (!a.posseReady()) return "Moshpits are off on this server right now.";
        if (!a.reachBothWays() || !a.targetMayBeChallenged()) return "You can't challenge that player.";
        if (a.eitherBusy()) return "One of you is busy. Try again soon.";
        if (a.coolingDown()) return "They're not up for a moshpit right now. Try again in a minute.";
        if (!a.challengerHasFighters()) return "None of your Mobbits can fight yet.";
        if (!a.targetHasFighters()) return "They don't have a Mobbit that can fight yet.";
        return null;
    }

    /** Whether a crouch-click is a challenge attempt at all. Without a Mobbit out, or at yourself, it's nothing. */
    public static boolean isAttempt(Ask a) {
        return !a.selfTarget() && a.mobbitOut();
    }

    /** The Mobbits picked for a player who didn't choose in time: the strongest that fight, highest level first. */
    public static <T> List<T> best(List<T> mobbits, java.util.function.Predicate<T> fights, java.util.function.ToIntFunction<T> level, int n) {
        List<T> list = new ArrayList<>();
        for (T c : mobbits) if (fights.test(c)) list.add(c);
        list.sort(Comparator.comparingInt(level).reversed());
        return List.copyOf(list.subList(0, Math.min(n, list.size())));
    }

    /**
     * Which arena design a pair gets: from a hash of the two players, the same whichever challenged, mixed with the
     * day, so a pair often gets "their" arena and it still rotates. -1 when there are no designs.
     */
    public static int design(int designs, UUID a, UUID b, long epochDay) {
        if (designs <= 0) return -1;
        String first = a.compareTo(b) <= 0 ? a.toString() : b.toString(), second = a.compareTo(b) <= 0 ? b.toString() : a.toString();
        long day = epochDay / 3; // a pair keeps its arena for three days at a time
        byte[] h;
        try {
            h = MessageDigest.getInstance("SHA-256").digest((first + "|" + second + "|" + day).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        int v = ((h[0] & 0xff) << 24) | ((h[1] & 0xff) << 16) | ((h[2] & 0xff) << 8) | (h[3] & 0xff);
        return Math.floorMod(v, designs);
    }
}
