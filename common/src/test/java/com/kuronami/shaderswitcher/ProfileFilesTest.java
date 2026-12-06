package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.files.ProfileFiles;
import com.kuronami.shaderswitcher.profile.Profile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileFilesTest {
    @TempDir
    Path temp;

    @Test
    void snapshotCopiesPackOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "shadowMapResolution=2048\n");

        boolean copied = ProfileFiles.snapshot(shaderpacks, "CoolPack", profiles, "CoolPack (2)");

        assertTrue(copied);
        assertEquals("shadowMapResolution=2048\n",
                Files.readString(profiles.resolve("CoolPack (2).txt")));
    }

    @Test
    void snapshotWithoutOptionFileRecordsNone() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);

        boolean copied = ProfileFiles.snapshot(shaderpacks, "PlainPack", temp.resolve("profiles"), "PlainPack");

        assertFalse(copied);
    }

    @Test
    void restoreWritesSnapshotBack() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profiles);
        Files.writeString(profiles.resolve("Day.txt"), "old setting\n");
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "new setting\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Day", "CoolPack", true, true));

        assertEquals("old setting\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
    }

    @Test
    void restoreWithoutOverridesLeavesOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "leftover\n");

        ProfileFiles.restore(shaderpacks, temp.resolve("profiles"),
                new Profile("Plain", "CoolPack", true, false));

        assertEquals("leftover\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
    }

    @Test
    void restoreWithMissingSnapshotLeavesOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "current\n");

        ProfileFiles.restore(shaderpacks, temp.resolve("profiles"),
                new Profile("Day", "CoolPack", true, true));

        assertEquals("current\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
    }

    @Test
    void invalidPackNamesAreRejected() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);
        Files.writeString(temp.resolve("evil.txt"), "outside\n");

        assertTrue(ProfileFiles.isValidPackName(shaderpacks, "Cool Pack"));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, "../evil"));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, "a/b"));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, "a\\b"));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, ".."));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, " "));
        assertFalse(ProfileFiles.isValidPackName(shaderpacks, null));

        assertFalse(ProfileFiles.snapshot(shaderpacks, "../evil", temp.resolve("profiles"), "Bad"));
        ProfileFiles.restore(shaderpacks, temp.resolve("profiles"),
                new Profile("Bad", "../evil", true, true));
        assertEquals("outside\n", Files.readString(temp.resolve("evil.txt")));
    }
}
