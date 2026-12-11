package com.extantape.mobbitmoshpit.world;

import java.util.BitSet;

/**
 * The arena's room slots, with no world in sight so it can be tested on its own. Each match running at once holds one
 * slot; slot {@code n} is centered {@code n * SPACING} blocks east of the arena's origin, so rooms never touch. A full
 * arena refuses the next match, and a slot freed by a finished match is the first handed out again.
 */
public final class Rooms {
    /** Blocks between room centers, and how many rooms can run at once. */
    public static final int SPACING = 256, CAPACITY = 64;
    /** Every room's center sits on this z line. */
    public static final double CENTER_Z = 0.5;
    /** How far a room reaches from its center, sideways: half a full-size design, plus a block of slack. */
    public static final int REACH = Arena.ROOM / 2 + 2;
    /** How far below the floor and above it a player still counts as in the room. */
    static final int BELOW = 6, ABOVE = 34;

    private final int capacity;
    private final BitSet used = new BitSet();

    public Rooms(int capacity) {
        this.capacity = capacity;
    }

    /** A free slot, the lowest first, or -1 when every room is in use. */
    public int claim() {
        int slot = used.nextClearBit(0);
        if (slot >= capacity) return -1;
        used.set(slot);
        return slot;
    }

    /** Frees a slot. False if it wasn't in use. */
    public boolean release(int slot) {
        if (slot < 0 || !used.get(slot)) return false;
        used.clear(slot);
        return true;
    }

    public boolean isUsed(int slot) {
        return slot >= 0 && used.get(slot);
    }

    public int inUse() {
        return used.cardinality();
    }

    public int capacity() {
        return capacity;
    }

    public static double centerX(int slot) {
        return slot * (double) SPACING + 0.5;
    }

    /** True when a point is within a room's space: its floor area and the air above it, but not the void around it. */
    public static boolean inside(int slot, double x, double y, double z) {
        return Math.abs(x - centerX(slot)) <= REACH && Math.abs(z - CENTER_Z) <= REACH
                && y >= Arena.Y - BELOW && y <= Arena.Y + ABOVE;
    }
}
