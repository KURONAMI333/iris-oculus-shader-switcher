package com.kuronami.shaderswitcher;

import com.kuronami.shaderswitcher.iris.IrisBridge;
import com.kuronami.shaderswitcher.profile.Profile;
import com.kuronami.shaderswitcher.profile.ProfileStore;
import com.kuronami.shaderswitcher.service.SwitcherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwitcherServiceTest {
    @TempDir
    Path temp;

    private Path shaderpacks;
    private Path profilesDir;
    private Path storeFile;
    private FakeBridge bridge;

    @BeforeEach
    void setUp() throws Exception {
        shaderpacks = temp.resolve("shaderpacks");
        profilesDir = temp.resolve("profiles");
        storeFile = temp.resolve("config").resolve("shaderswitcher.json");
        Files.createDirectories(shaderpacks);
        Files.createDirectories(profilesDir);
        bridge = new FakeBridge(shaderpacks);
    }

    private SwitcherService loadedService() throws Exception {
        SwitcherService service = new SwitcherService(bridge, storeFile, profilesDir);
        service.load();
        return service;
    }

    private void seedStore(ProfileStore store) throws Exception {
        store.save(storeFile);
    }

    private void createPack(String packName) throws Exception {
        Files.createFile(shaderpacks.resolve(packName));
    }

    private long backupFileCount() throws Exception {
        Path backup = profilesDir.resolve("_backup");
        if (!Files.isDirectory(backup)) {
            return 0;
        }
        try (var entries = Files.list(backup)) {
            return entries.filter(Files::isRegularFile).count();
        }
    }

    private String savedName(SwitcherService.Label label) {
        assertTrue(label.translatable());
        assertEquals(SwitcherService.KEY_SAVED, label.text());
        return (String) label.args().get(0);
    }

    @Test
    void lastAppliedSurvivesRestartAndDisambiguatesSamePackProfiles() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("X", "Pack", true, true));
        seed.addProfile(new Profile("X (2)", "Pack", true, true));
        seed.setLastAppliedProfileName("X (2)");
        seedStore(seed);
        bridge.pack = "Pack";
        bridge.enabled = true;

        SwitcherService service = loadedService();

        assertEquals("X (2)", service.currentProfileName());
    }

    @Test
    void pressSaveUpdatesLastAppliedSoBindTargetsNewProfile() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Pack", "Pack", true, false));
        seedStore(seed);
        bridge.pack = "Pack";
        bridge.enabled = true;
        Files.writeString(shaderpacks.resolve("Pack.txt"), "opts\n");
        SwitcherService service = loadedService();

        SwitcherService.Label saved = service.pressSave();

        assertEquals("Pack (2)", savedName(saved));
        assertEquals("Pack (2)", service.store().lastAppliedProfileName());
        SwitcherService.Label bound = service.pressBindToDimension("minecraft:the_nether");
        assertEquals(SwitcherService.KEY_BOUND, bound.text());
        assertEquals("minecraft:the_nether", bound.args().get(0));
        assertEquals("Pack (2)", bound.args().get(1));
        assertEquals("Pack (2)", service.store().ruleFor("minecraft:the_nether").orElseThrow());

        SwitcherService restarted = loadedService();
        assertEquals("Pack (2)", restarted.store().lastAppliedProfileName());
        assertEquals("Pack (2)", restarted.store().ruleFor("minecraft:the_nether").orElseThrow());
    }

    @Test
    void applyByNamePersistsLastAppliedToDisk() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("P", "PackP", true, false));
        seed.addProfile(new Profile("Q", "PackQ", true, false));
        seedStore(seed);
        createPack("PackQ");
        bridge.pack = "PackP";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        service.applyByName("Q");

        assertEquals("PackQ", bridge.pack);
        SwitcherService restarted = loadedService();
        assertEquals("Q", restarted.store().lastAppliedProfileName());
        assertEquals("Q", restarted.currentProfileName());
    }

    @Test
    void switchingWritesLiveOptionFileBackToPreviousProfile() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("P", "PackP", true, true));
        seed.addProfile(new Profile("Q", "PackQ", true, false));
        seed.setLastAppliedProfileName("P");
        seedStore(seed);
        createPack("PackQ");
        Files.writeString(profilesDir.resolve("P.txt"), "old\n");
        Files.writeString(shaderpacks.resolve("PackP.txt"), "edited\n");
        bridge.pack = "PackP";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        service.applyByName("Q");

        assertEquals("edited\n", Files.readString(profilesDir.resolve("P.txt")));
        assertEquals("PackQ", bridge.pack);
    }

    @Test
    void switchingFromOffWritesNothingBack() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("P", "PackP", true, true));
        seed.setLastAppliedProfileName("OFF");
        seedStore(seed);
        createPack("PackP");
        Files.writeString(profilesDir.resolve("P.txt"), "old\n");
        Files.writeString(shaderpacks.resolve("PackP.txt"), "edited\n");
        bridge.pack = "PackP";
        bridge.enabled = false;
        SwitcherService service = loadedService();

        service.applyByName("P");

        assertEquals("old\n", Files.readString(profilesDir.resolve("P.txt")));
        assertTrue(bridge.enabled);
        assertEquals("PackP", bridge.pack);
    }

    @Test
    void profileWithInvalidPackNameIsNotApplied() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Bad", "../evil", true, false));
        seedStore(seed);
        bridge.pack = "PackP";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        SwitcherService.Label label = service.applyByName("Bad");

        assertTrue(label.translatable());
        assertEquals(SwitcherService.KEY_NO_PACK, label.text());
        assertEquals(0, bridge.applyCalls);
        assertNull(service.store().lastAppliedProfileName());
    }

    @Test
    void profileWhosePackWasDeletedIsNotAppliedAndLeavesNoOptionFile() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Gone", "Deleted.zip", true, false));
        seedStore(seed);
        bridge.pack = "PackP";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        SwitcherService.Label label = service.applyByName("Gone");

        assertEquals(SwitcherService.KEY_NO_PACK, label.text());
        assertEquals(0, bridge.applyCalls);
        assertFalse(Files.exists(shaderpacks.resolve("Deleted.zip.txt")));
    }

    @Test
    void defaultSaveThenCustomSaveThenBackRestoresBoth() throws Exception {
        createPack("TestB.zip");
        bridge.pack = "TestB.zip";
        bridge.enabled = true;
        SwitcherService service = loadedService();
        Path optionFile = shaderpacks.resolve("TestB.zip.txt");

        // Saved while the pack is at its default settings: Iris has no .txt.
        assertEquals("TestB.zip", savedName(service.pressSave()));
        assertFalse(Files.exists(optionFile));

        // The player raises the settings, then saves a second profile.
        Files.writeString(optionFile, "shadowMapResolution=4096\n");
        assertEquals("TestB.zip (2)", savedName(service.pressSave()));
        assertEquals("shadowMapResolution=4096\n", Files.readString(profilesDir.resolve("TestB.zip (2).txt")));

        // Back to the default-settings profile: the .txt must disappear so
        // Iris falls back to every default, not stay on Ultra.
        service.applyByName("TestB.zip");
        assertFalse(Files.exists(optionFile));

        // Back to the custom profile: its snapshot returns.
        service.applyByName("TestB.zip (2)");
        assertEquals("shadowMapResolution=4096\n", Files.readString(optionFile));
    }

    @Test
    void resettingEveryValueInIrisTurnsTheProfileBackIntoDefaultSettings() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Ultra", "TestB.zip", true, true));
        seed.addProfile(new Profile("Other", "Other.zip", true, false));
        seed.setLastAppliedProfileName("Ultra");
        seedStore(seed);
        Files.writeString(profilesDir.resolve("Ultra.txt"), "shadowMapResolution=4096\n");
        createPack("TestB.zip");
        createPack("Other.zip");
        bridge.pack = "TestB.zip";
        bridge.enabled = true;
        SwitcherService service = loadedService();
        Path optionFile = shaderpacks.resolve("TestB.zip.txt");

        // Iris deletes <pack>.txt when every value is back at the default.
        service.applyByName("Other");
        assertFalse(Files.exists(profilesDir.resolve("Ultra.txt")));
        assertFalse(service.store().profileByName("Ultra").orElseThrow().hasOverrides());
        assertFalse(ProfileStore.load(storeFile).profileByName("Ultra").orElseThrow().hasOverrides());

        // Returning to the profile now applies the defaults, not stale settings.
        service.applyByName("Ultra");
        assertFalse(Files.exists(optionFile));
        assertFalse(Files.exists(profilesDir.resolve("Ultra.txt")));
    }

    @Test
    void unmanagedOptionFileIsBackedUpInsteadOfLost() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Photo", "Photo.zip", true, false));
        seed.addProfile(new Profile("Live", "TestB.zip", true, false));
        seed.setLastAppliedProfileName("Live");
        seedStore(seed);
        createPack("Photo.zip");
        createPack("TestB.zip");
        // Settings for Photo.zip the player made without ever applying it here.
        Files.writeString(shaderpacks.resolve("Photo.zip.txt"), "hand made\n");
        bridge.pack = "TestB.zip";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        service.applyByName("Photo");

        assertFalse(Files.exists(shaderpacks.resolve("Photo.zip.txt")));
        assertEquals("hand made\n", Files.readString(profilesDir.resolve("_backup").resolve("Photo.zip.txt")));
    }

    @Test
    void switchingNeverLosesTheAppliedProfilesOwnSettings() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Day", "TestB.zip", true, true));
        seed.addProfile(new Profile("Night", "Other.zip", true, false));
        seed.setLastAppliedProfileName("Day");
        seedStore(seed);
        createPack("TestB.zip");
        createPack("Other.zip");
        Files.writeString(profilesDir.resolve("Day.txt"), "old\n");
        Files.writeString(shaderpacks.resolve("TestB.zip.txt"), "edited\n");
        bridge.pack = "TestB.zip";
        bridge.enabled = true;
        SwitcherService service = loadedService();

        service.applyByName("Night");
        service.applyByName("Day");

        assertTrue(Files.exists(shaderpacks.resolve("TestB.zip.txt")));
        assertEquals("edited\n", Files.readString(shaderpacks.resolve("TestB.zip.txt")));
        assertFalse(Files.exists(profilesDir.resolve("_backup").resolve("TestB.zip.txt")));
    }

    @Test
    void cyclingThroughOffBackToDefaultDoesNotGrowBackups() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Default", "PackP", true, false));
        seed.addProfile(new Profile("Ultra", "PackP", true, true));
        seed.setLastAppliedProfileName("Ultra");
        seedStore(seed);
        createPack("PackP");
        Files.writeString(profilesDir.resolve("Ultra.txt"), "ultra\n");
        Files.writeString(shaderpacks.resolve("PackP.txt"), "ultra\n");
        bridge.pack = "PackP";
        bridge.enabled = true;
        SwitcherService service = loadedService();
        Path optionFile = shaderpacks.resolve("PackP.txt");

        // Two full [Default, Ultra, OFF] rounds, restarting in between: the
        // option file Ultra left behind matches Ultra's snapshot, so passing
        // through OFF back to Default must not back it up again.
        for (int round = 0; round < 2; round++) {
            service.pressNext();
            assertEquals(0, backupFileCount());
            service.pressNext();
            assertFalse(Files.exists(optionFile));
            assertEquals(0, backupFileCount());
            service.pressNext();
            assertEquals("ultra\n", Files.readString(optionFile));
            assertEquals(0, backupFileCount());
            if (round == 0) {
                service = loadedService();
            }
        }
    }

    @Test
    void switchingToCustomProfileBacksUpUnmanagedDifferentOptionFile() throws Exception {
        ProfileStore seed = new ProfileStore();
        seed.addProfile(new Profile("Ultra", "PackP", true, true));
        seed.setLastAppliedProfileName("OFF");
        seedStore(seed);
        createPack("PackP");
        Files.writeString(profilesDir.resolve("Ultra.txt"), "ultra\n");
        // Hand-made settings for the same pack, never written back to a profile.
        Files.writeString(shaderpacks.resolve("PackP.txt"), "hand made\n");
        bridge.pack = "PackP";
        bridge.enabled = false;
        SwitcherService service = loadedService();

        service.applyByName("Ultra");

        assertEquals("ultra\n", Files.readString(shaderpacks.resolve("PackP.txt")));
        assertEquals("hand made\n", Files.readString(profilesDir.resolve("_backup").resolve("PackP.txt")));
        assertEquals(1, backupFileCount());
    }

    private static final class FakeBridge implements IrisBridge {
        private final Path shaderpacks;
        private String pack;
        private boolean enabled;
        private int applyCalls;

        FakeBridge(Path shaderpacks) {
            this.shaderpacks = shaderpacks;
        }

        @Override
        public String currentPackName() {
            return pack;
        }

        @Override
        public boolean shadersEnabled() {
            return enabled;
        }

        @Override
        public Path shaderpacksDirectory() {
            return shaderpacks;
        }

        @Override
        public void apply(String packName, boolean enabled) {
            this.pack = packName;
            this.enabled = enabled;
            this.applyCalls++;
        }

        @Override
        public void applyOff() {
            this.enabled = false;
        }
    }
}
