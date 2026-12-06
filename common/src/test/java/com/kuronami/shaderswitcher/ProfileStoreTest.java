package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.profile.Profile;
import com.kuronami.shaderswitcher.profile.ProfileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileStoreTest {
    @TempDir
    Path temp;

    @Test
    void roundTripsProfilesAndRules() throws Exception {
        ProfileStore store = new ProfileStore();
        store.addProfile(new Profile("Day \"quoted\"", "Pack A", true, true));
        store.addProfile(new Profile("Night", "Pack B", true, false));
        store.putRule("minecraft:the_nether", "Night");
        store.putRule("minecraft:the_end", "OFF");

        Path file = temp.resolve("config").resolve("shaderswitcher.json");
        store.save(file);
        ProfileStore loaded = ProfileStore.load(file);

        assertEquals(List.of("Day \"quoted\"", "Night"), loaded.profileNamesInOrder());
        Profile day = loaded.profileByName("Day \"quoted\"").orElseThrow();
        assertEquals("Pack A", day.packName());
        assertTrue(day.hasOverrides());
        assertEquals("Night", loaded.ruleFor("minecraft:the_nether").orElseThrow());
        assertEquals("OFF", loaded.ruleFor("minecraft:the_end").orElseThrow());
    }

    @Test
    void missingFileLoadsEmptyStore() throws Exception {
        ProfileStore loaded = ProfileStore.load(temp.resolve("absent.json"));
        assertTrue(loaded.profiles().isEmpty());
        assertTrue(loaded.dimensionRules().isEmpty());
    }

    @Test
    void ruleRegistrationOverwrites() {
        ProfileStore store = new ProfileStore();
        store.putRule("minecraft:overworld", "A");
        store.putRule("minecraft:overworld", "B");
        assertEquals("B", store.ruleFor("minecraft:overworld").orElseThrow());
    }

    @Test
    void addProfileReplacesSameNameInPlace() {
        ProfileStore store = new ProfileStore();
        store.addProfile(new Profile("A", "Pack1", true, true));
        store.addProfile(new Profile("B", "Pack2", true, true));
        store.addProfile(new Profile("A", "Pack3", true, false));
        assertEquals(List.of("A", "B"), store.profileNamesInOrder());
        assertEquals("Pack3", store.profileByName("A").orElseThrow().packName());
    }
}
