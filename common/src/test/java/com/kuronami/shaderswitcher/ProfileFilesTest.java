package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.files.ProfileFiles;
import com.kuronami.shaderswitcher.profile.Profile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Day", "CoolPack", true, true), true);

        assertEquals("old setting\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
    }

    @Test
    void restoreWithoutOverridesDeletesOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "leftover\n");

        ProfileFiles.restore(shaderpacks, temp.resolve("profiles"),
                new Profile("Plain", "CoolPack", true, false), true);

        assertFalse(Files.exists(shaderpacks.resolve("CoolPack.txt")));
        assertFalse(Files.exists(temp.resolve("profiles").resolve("_backup")));
    }

    @Test
    void unmanagedOptionFileIsBackedUpBeforeDeletion() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profiles);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "manual settings\n");
        Files.createDirectories(profiles.resolve("_backup"));
        Files.writeString(profiles.resolve("_backup").resolve("CoolPack.txt"), "older backup\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Plain", "CoolPack", true, false), false);

        assertFalse(Files.exists(shaderpacks.resolve("CoolPack.txt")));
        assertEquals("older backup\n", Files.readString(profiles.resolve("_backup").resolve("CoolPack.txt")));
        try (var entries = Files.list(profiles.resolve("_backup"))) {
            List<Path> files = entries.toList();
            assertEquals(2, files.size());
            Path stamped = files.stream()
                    .filter(p -> p.getFileName().toString().startsWith("CoolPack-"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no timestamped backup in " + files));
            assertEquals("manual settings\n", Files.readString(stamped));
        }
    }

    @Test
    void unmanagedOptionFileIsBackedUpWithoutAnOlderBackup() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "manual settings\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Plain", "CoolPack", true, false), false);

        assertEquals("manual settings\n", Files.readString(profiles.resolve("_backup").resolve("CoolPack.txt")));
    }

    @Test
    void restoreWithMissingSnapshotLeavesOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "current\n");

        ProfileFiles.restore(shaderpacks, temp.resolve("profiles"),
                new Profile("Day", "CoolPack", true, true), false);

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
                new Profile("Bad", "../evil", true, true), true);
        assertEquals("outside\n", Files.readString(temp.resolve("evil.txt")));
    }

    @Test
    void snapshotNameReplacesCharactersWindowsForbids() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "opts\n");

        ProfileFiles.snapshot(shaderpacks, "CoolPack", profiles, "Nether: Dark");
        ProfileFiles.snapshot(shaderpacks, "CoolPack", profiles, "Photo. ");
        ProfileFiles.snapshot(shaderpacks, "CoolPack", profiles, "a<b>c\"d|e?f*g");

        assertTrue(Files.isRegularFile(profiles.resolve("Nether_ Dark.txt")));
        assertTrue(Files.isRegularFile(profiles.resolve("Photo_.txt")));
        assertTrue(Files.isRegularFile(profiles.resolve("a_b_c_d_e_f_g.txt")));
    }

    @Test
    void discardSnapshotMovesSnapshotToBackupInsteadOfDeletingIt() throws Exception {
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(profiles);
        Files.writeString(profiles.resolve("Day.txt"), "opts\n");

        ProfileFiles.discardSnapshot(profiles, "Day");
        ProfileFiles.discardSnapshot(profiles, "Absent");

        assertFalse(Files.exists(profiles.resolve("Day.txt")));
        assertEquals("opts\n", Files.readString(profiles.resolve("_backup").resolve("Day.txt")));
        try (var entries = Files.list(profiles.resolve("_backup"))) {
            assertEquals(1, entries.count());
        }
    }

    @Test
    void restoreWithOverridesBacksUpUnmanagedDifferentOptionFile() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profiles);
        Files.writeString(profiles.resolve("Day.txt"), "snapshot setting\n");
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "hand made setting\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Day", "CoolPack", true, true), false);

        assertEquals("snapshot setting\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
        assertEquals("hand made setting\n", Files.readString(profiles.resolve("_backup").resolve("CoolPack.txt")));
    }

    @Test
    void restoreWithOverridesSkipsBackupWhenOptionFileMatchesAnotherProfilesSnapshot() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profiles);
        Files.writeString(profiles.resolve("Day.txt"), "day setting\n");
        Files.writeString(profiles.resolve("Night.txt"), "night setting\n");
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "night setting\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Day", "CoolPack", true, true), false);

        assertEquals("day setting\n", Files.readString(shaderpacks.resolve("CoolPack.txt")));
        assertFalse(Files.exists(profiles.resolve("_backup")));
    }

    @Test
    void restoreToDefaultSkipsBackupWhenOptionFileMatchesSomeProfilesSnapshot() throws Exception {
        Path shaderpacks = temp.resolve("shaderpacks");
        Path profiles = temp.resolve("profiles");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profiles);
        Files.writeString(profiles.resolve("Ultra.txt"), "ultra setting\n");
        Files.writeString(shaderpacks.resolve("CoolPack.txt"), "ultra setting\n");

        ProfileFiles.restore(shaderpacks, profiles, new Profile("Plain", "CoolPack", true, false), false);

        assertFalse(Files.exists(shaderpacks.resolve("CoolPack.txt")));
        assertFalse(Files.exists(profiles.resolve("_backup")));
    }
}
