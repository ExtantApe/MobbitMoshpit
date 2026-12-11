package com.extantape.mobbitmoshpit.world;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoomsTest {
    @Test
    void everyMatchAtOnceGetsItsOwnRoom() {
        Rooms rooms = new Rooms(Rooms.CAPACITY);
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < Rooms.CAPACITY; i++) assertTrue(seen.add(rooms.claim()), "room handed out twice");
        assertEquals(Rooms.CAPACITY, rooms.inUse());
    }

    @Test
    void oneMoreThanFitsIsRefusedAndAFreedRoomIsUsedAgain() {
        Rooms rooms = new Rooms(2);
        assertEquals(0, rooms.claim());
        assertEquals(1, rooms.claim());
        assertEquals(-1, rooms.claim(), "a third match at once must be refused");
        assertTrue(rooms.release(0));
        assertTrue(rooms.isUsed(1), "freeing one room leaves the other match's room alone");
        assertEquals(0, rooms.claim(), "the freed room is used again");
        assertEquals(-1, rooms.claim());
    }

    @Test
    void releasingARoomTwiceOrOneNeverClaimedDoesNothing() {
        Rooms rooms = new Rooms(4);
        int a = rooms.claim(), b = rooms.claim();
        assertTrue(rooms.release(a));
        assertFalse(rooms.release(a));
        assertFalse(rooms.release(3));
        assertFalse(rooms.release(-1));
        assertTrue(rooms.isUsed(b));
        assertEquals(1, rooms.inUse());
    }

    @Test
    void roomsNeverOverlap() {
        // The farthest anything in a room reaches from its center must stay well short of half the spacing.
        assertTrue(Rooms.REACH * 2 < Rooms.SPACING, "rooms would touch");
        for (int a = 0; a < Rooms.CAPACITY; a++) {
            assertTrue(Rooms.inside(a, Rooms.centerX(a), Arena.Y + 1, Rooms.CENTER_Z));
            for (int b = 0; b < Rooms.CAPACITY; b++) {
                if (a == b) continue;
                assertFalse(Rooms.inside(a, Rooms.centerX(b), Arena.Y + 1, Rooms.CENTER_Z), "room " + a + " reaches room " + b);
            }
        }
    }

    @Test
    void theWatchSpotsAndTheRingAreInsideTheRoomAndTheVoidIsNot() {
        double cx = Rooms.centerX(5), cz = Rooms.CENTER_Z, y = Arena.Y + 1;
        assertTrue(Rooms.inside(5, cx - Arena.WATCH, y, cz));
        assertTrue(Rooms.inside(5, cx + Arena.WATCH, y, cz));
        assertTrue(Rooms.inside(5, cx + Arena.ROOM / 2.0, y + 29, cz - Arena.ROOM / 2.0), "a tall design's corner");
        assertFalse(Rooms.inside(5, cx, Arena.Y - 20, cz), "fallen below the floor");
        assertFalse(Rooms.inside(5, cx + 40, y, cz), "walked off the edge");
        assertFalse(Rooms.inside(5, cx, y, cz + 40));
    }
}
