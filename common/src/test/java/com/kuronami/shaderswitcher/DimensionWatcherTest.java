package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.core.DimensionWatcher;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DimensionWatcherTest {
    private static final Map<String, String> RULES = Map.of(
            "minecraft:the_nether", "NetherProfile",
            "minecraft:overworld", "OFF");

    private static Supplier<String> current(String name) {
        return () -> name;
    }

    @Test
    void firesAfterStableTicks() {
        DimensionWatcher watcher = new DimensionWatcher();
        Optional<String> fired = Optional.empty();
        for (int i = 0; i < 25; i++) {
            Optional<String> result = watcher.feed("minecraft:the_nether", false, false, RULES, current("DayProfile"));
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
            assertTrue(watcher.feed("minecraft:the_nether", false, false, RULES, current("DayProfile")).isEmpty());
        }
        assertTrue(watcher.feed("minecraft:the_nether", true, false, RULES, current("DayProfile")).isEmpty());
        assertTrue(watcher.feed("minecraft:the_nether", false, false, RULES, current("DayProfile")).isEmpty());
    }

    @Test
    void loadingBlocksFiring() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("minecraft:the_nether", false, true, RULES, current("DayProfile")).isEmpty());
        }
    }

    @Test
    void unregisteredDimensionNeverFires() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("custom:elsewhere", false, false, RULES, current("DayProfile")).isEmpty());
        }
    }

    @Test
    void alreadyAppliedProfileFiresNothing() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 25; i++) {
            assertTrue(watcher.feed("minecraft:the_nether", false, false, RULES, current("NetherProfile")).isEmpty());
        }
    }

    @Test
    void firesOncePerDimensionEntry() {
        DimensionWatcher watcher = new DimensionWatcher();
        for (int i = 0; i < 20; i++) {
            watcher.feed("minecraft:overworld", false, false, RULES, current("NetherProfile"));
        }
        for (int i = 0; i < 30; i++) {
            assertTrue(watcher.feed("minecraft:overworld", false, false, RULES, current("OFF")).isEmpty());
        }
    }

    @Test
    void currentProfileIsOnlyReadWhenTheRuleCouldFire() {
        DimensionWatcher watcher = new DimensionWatcher();
        int[] reads = {0};
        Supplier<String> counted = () -> {
            reads[0]++;
            return "DayProfile";
        };
        // An unregistered dimension never needs the live profile.
        for (int i = 0; i < 25; i++) {
            watcher.feed("custom:elsewhere", false, false, RULES, counted);
        }
        assertEquals(0, reads[0]);
        // Ticks that cannot switch anything do not read it either.
        for (int i = 0; i < DimensionWatcher.STABLE_TICKS - 1; i++) {
            watcher.feed("minecraft:the_nether", false, false, RULES, counted);
        }
        assertEquals(0, reads[0]);
        // The tick that reaches the rule reads it once.
        assertTrue(watcher.feed("minecraft:the_nether", false, false, RULES, counted).isPresent());
        assertEquals(1, reads[0]);
        // Already handled dimensions stop reading it.
        for (int i = 0; i < 5; i++) {
            watcher.feed("minecraft:the_nether", false, false, RULES, counted);
        }
        assertEquals(1, reads[0]);
    }
}
