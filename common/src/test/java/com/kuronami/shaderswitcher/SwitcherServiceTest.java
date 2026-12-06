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

        assertEquals("Pack (2)", saved.text());
        assertEquals("Pack (2)", service.store().lastAppliedProfileName());
        service.pressBindToDimension("minecraft:the_nether");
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
