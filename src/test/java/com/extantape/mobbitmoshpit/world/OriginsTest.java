package com.extantape.mobbitmoshpit.world;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class OriginsTest {
    @TempDir Path dir;
    private final Logger log = Logger.getLogger("OriginsTest");
    private final UUID ann = UUID.randomUUID(), ben = UUID.randomUUID();
    private final Origins.Spot annSpot = new Origins.Spot("made_up_world", 101.25, 70.0, -33.75, 123.5f, -12.25f, "SURVIVAL");
    private final Origins.Spot benSpot = new Origins.Spot("made_up_nether", -8.5, 40.0, 16.5, -90f, 0f, "CREATIVE");

    @Test
    void aSpotReadsBackExactly() {
        Origins o = new Origins(dir.toFile(), log);
        assertTrue(o.write(ann, annSpot));
        assertTrue(o.has(ann));
        assertEquals(annSpot, o.read(ann));
        assertNull(o.read(ben));
    }

    @Test
    void aCrashKeepsTheSpotForTheNextStart() {
        new Origins(dir.toFile(), log).write(ann, annSpot);
        Origins afterRestart = new Origins(dir.toFile(), log);
        assertTrue(afterRestart.has(ann));
        assertEquals(annSpot, afterRestart.read(ann));
    }

    @Test
    void noHalfWrittenFileIsLeft() throws IOException {
        Origins o = new Origins(dir.toFile(), log);
        o.write(ann, annSpot);
        try (var files = Files.list(dir)) {
            assertEquals(0, files.filter(p -> p.getFileName().toString().endsWith(".tmp")).count());
        }
    }

    @Test
    void bothSpotsAreSavedOrNeither() throws IOException {
        Origins o = new Origins(dir.toFile(), log);
        // Something in the way of Ben's file (a folder with a file in it), so his can't be written.
        File blocker = new File(dir.toFile(), ben + ".yml");
        assertTrue(blocker.mkdir());
        assertTrue(new File(blocker, "x").createNewFile());
        Map<UUID, Origins.Spot> both = new LinkedHashMap<>();
        both.put(ann, annSpot);
        both.put(ben, benSpot);
        assertFalse(o.writeAll(both));
        assertFalse(o.has(ann), "Ann's spot must not be left behind, or she'd be moved on her next join");
    }

    @Test
    void aFailedPairPutsBackASpotThatWasAlreadyThere() throws IOException {
        Origins o = new Origins(dir.toFile(), log);
        Origins.Spot older = new Origins.Spot("made_up_world", 1, 2, 3, 0f, 0f, "ADVENTURE");
        o.write(ann, older);
        File blocker = new File(dir.toFile(), ben + ".yml");
        assertTrue(blocker.mkdir());
        assertTrue(new File(blocker, "x").createNewFile());
        Map<UUID, Origins.Spot> both = new LinkedHashMap<>();
        both.put(ann, annSpot);
        both.put(ben, benSpot);
        assertFalse(o.writeAll(both));
        assertEquals(older, o.read(ann));
    }

    @Test
    void aPairIsSavedTogether() {
        Origins o = new Origins(dir.toFile(), log);
        assertTrue(o.writeAll(Map.of(ann, annSpot, ben, benSpot)));
        assertEquals(annSpot, o.read(ann));
        assertEquals(benSpot, o.read(ben));
    }

    @Test
    void discardRemovesOnlyThatPlayer() {
        Origins o = new Origins(dir.toFile(), log);
        o.write(ann, annSpot);
        o.write(ben, benSpot);
        o.discard(ann);
        assertFalse(o.has(ann));
        assertEquals(benSpot, o.read(ben));
    }
}
