package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.DimensionWatcher;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DimensionWatcherTest {
    private static final Map<String, String> RULES = Map.of(
            "minecraft:the_nether", "NetherProfile",
            "minecraft:overworld", "OFF");

    @Test
    void firesAfterStableTicks() {
        DimensionWatcher watcher = new DimensionWatcher();
        Optional<String> fired = Optional.empty();
        for (int i = 0; i < 25; i++) {
            Optional<String> result = watcher.feed("minecraft:the_nether", false, false, "DayProfile", RULES);
            if (result.isPresent()) {
                fired = result;
            }
        }
        assertEquals(Optional.of("NetherProfile"), fired);
    }

    @Test
    void screenOpenRestartsStabilityCount() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 19; i++) {
            assertTrue(watcher.feed("minecraft:the_nether", false, false, "DayProfile", RULES).isEmpty());
        }
        assertTrue(watcher.feed("minecraft:the_nether", true, false, "DayProfile", RULES).isEmpty());
        assertTrue(watcher.feed("minecraft:the_nether", false, false, "DayProfile", RULES).isEmpty());
    }

    @Test
    void loadingBlocksFiring() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("minecraft:the_nether", false, true, "DayProfile", RULES).isEmpty());
        }
    }

    @Test
    void unregisteredDimensionNeverFires() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("custom:elsewhere", false, false, "DayProfile", RULES).isEmpty());
        }
    }

    @Test
    void alreadyAppliedProfileFiresNothing() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 25; i++) {
            assertTrue(watcher.feed("minecraft:the_nether", false, false, "NetherProfile", RULES).isEmpty());
        }
    }

    @Test
    void firesOncePerDimensionEntry() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 20; i++) {
            watcher.feed("minecraft:overworld", false, false, "NetherProfile", RULES);
        }
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("minecraft:overworld", false, false, "OFF", RULES).isEmpty());
        }
    }
}
