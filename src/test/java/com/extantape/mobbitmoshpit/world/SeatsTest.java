package com.extantape.mobbitmoshpit.world;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeatsTest {
    private final UUID ann = UUID.randomUUID(), ben = UUID.randomUUID(), cat = UUID.randomUUID(), dot = UUID.randomUUID();

    @Test
    void twoPairsPlayAtOnceWithoutTouchingEachOther() {
        Seats<String> seats = new Seats<>();
        assertTrue(seats.seat(ann, ben, "one"));
        assertTrue(seats.seat(cat, dot, "two"));
        assertEquals("one", seats.of(ann));
        assertEquals("one", seats.of(ben));
        assertEquals("two", seats.of(cat));
        seats.unseat(ann, "one");
        seats.unseat(ben, "one");
        assertNull(seats.of(ann));
        assertEquals("two", seats.of(cat), "ending one match leaves the other alone");
        assertEquals("two", seats.of(dot));
    }

    @Test
    void nobodyIsInTwoMatches() {
        Seats<String> seats = new Seats<>();
        assertTrue(seats.seat(ann, ben, "one"));
        assertFalse(seats.seat(ann, cat, "two"), "the challenger is already in a match");
        assertFalse(seats.seat(cat, ben, "two"), "the one challenged is already in a match");
        assertNull(seats.of(cat), "a refused match seats nobody");
        assertEquals("one", seats.of(ann));
    }

    @Test
    void nobodyFightsThemselves() {
        Seats<String> seats = new Seats<>();
        assertFalse(seats.seat(ann, ann, "one"));
        assertNull(seats.of(ann));
    }

    @Test
    void unseatingOnlyLeavesTheMatchNamed() {
        Seats<String> seats = new Seats<>();
        seats.seat(ann, ben, "two");
        seats.unseat(ann, "one"); // a late call from an old match
        assertEquals("two", seats.of(ann));
    }
}
