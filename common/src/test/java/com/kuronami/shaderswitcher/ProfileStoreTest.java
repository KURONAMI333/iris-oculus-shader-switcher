package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.profile.Profile;
import com.kuronami.shaderswitcher.profile.ProfileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileStoreTest {
    @TempDir
    Path temp;

    private void assertBackedUpAndEmpty(String content) throws Exception {
        Path file = temp.resolve("shaderswitcher.json");
        Files.writeString(file, content);

        ProfileStore loaded = ProfileStore.load(file);

        assertTrue(loaded.profiles().isEmpty());
        assertNull(loaded.lastAppliedProfileName());
        assertFalse(Files.exists(file));
        assertEquals(content, Files.readString(temp.resolve("shaderswitcher.json.bak")));
    }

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
    void corruptJsonIsBackedUpAndLoadsEmpty() throws Exception {
        Path file = temp.resolve("shaderswitcher.json");
        String corrupt = "{\n  \"profiles\": [],\n}\n";
        Files.writeString(file, corrupt);
        Files.writeString(temp.resolve("shaderswitcher.json.bak"), "stale backup\n");

        ProfileStore loaded = ProfileStore.load(file);

        assertTrue(loaded.profiles().isEmpty());
        assertTrue(loaded.dimensionRules().isEmpty());
        assertNull(loaded.lastAppliedProfileName());
        assertFalse(Files.exists(file));
        assertEquals(corrupt, Files.readString(temp.resolve("shaderswitcher.json.bak")));
    }

    @Test
    void truncatedJsonIsBackedUpAndLoadsEmpty() throws Exception {
        Path file = temp.resolve("shaderswitcher.json");
        String truncated = "{\"profiles\": [{\"name\": \"Day\"";
        Files.writeString(file, truncated);

        ProfileStore loaded = ProfileStore.load(file);

        assertTrue(loaded.profiles().isEmpty());
        assertEquals(truncated, Files.readString(temp.resolve("shaderswitcher.json.bak")));
    }

    @Test
    void nonObjectRootIsBackedUp() throws Exception {
        assertBackedUpAndEmpty("[]\n");
        assertBackedUpAndEmpty("hello\n");
        assertBackedUpAndEmpty("\"shaderswitcher\"\n");
    }

    @Test
    void trailingCharactersAreBackedUp() throws Exception {
        assertBackedUpAndEmpty("{\"profiles\": [], \"dimensionRules\": {}} extra\n");
    }

    @Test
    void unterminatedStringIsBackedUp() throws Exception {
        assertBackedUpAndEmpty("{\"profiles\": [\"Day\n");
    }

    @Test
    void emptyNumberIsBackedUp() throws Exception {
        assertBackedUpAndEmpty("{\"profiles\": [x]}\n");
    }

    @Test
    void saveWritesAtomicallyAndRoundTrips() throws Exception {
        ProfileStore store = new ProfileStore();
        store.addProfile(new Profile("Day", "Pack", true, true));
        Path file = temp.resolve("config").resolve("shaderswitcher.json");

        store.save(file);
        assertFalse(Files.exists(temp.resolve("config").resolve("shaderswitcher.json.tmp")));
        assertEquals(List.of("Day"), ProfileStore.load(file).profileNamesInOrder());

        store.addProfile(new Profile("Night", "Pack", true, false));
        store.save(file);
        assertEquals(List.of("Day", "Night"), ProfileStore.load(file).profileNamesInOrder());
    }

    @Test
    void lastAppliedProfileNameRoundTrips() throws Exception {
        ProfileStore store = new ProfileStore();
        store.addProfile(new Profile("Pack", "Pack", true, true));
        store.addProfile(new Profile("Pack (2)", "Pack", true, true));
        store.setLastAppliedProfileName("Pack (2)");
        Path file = temp.resolve("shaderswitcher.json");

        store.save(file);

        assertEquals("Pack (2)", ProfileStore.load(file).lastAppliedProfileName());
    }

    @Test
    void fileWithoutLastAppliedLoadsNull() throws Exception {
        Path file = temp.resolve("shaderswitcher.json");
        Files.writeString(file, "{\"profiles\": [], \"dimensionRules\": {}}\n");

        assertNull(ProfileStore.load(file).lastAppliedProfileName());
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
