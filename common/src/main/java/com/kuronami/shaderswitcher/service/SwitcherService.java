package com.kuronami.shaderswitcher.service;

import com.kuronami.shaderswitcher.core.ProfileLogic;
import com.kuronami.shaderswitcher.files.ProfileFiles;
import com.kuronami.shaderswitcher.iris.IrisBridge;
import com.kuronami.shaderswitcher.profile.Profile;
import com.kuronami.shaderswitcher.profile.ProfileStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Orchestrates profile rotation, saving, dimension binding, and applying.
 * Loader code feeds it key presses and dimension observations and shows the
 * returned short label on the action bar.
 */
public final class SwitcherService {
    public static final String KEY_OFF = "message.shaderswitcher.off";
    public static final String KEY_NO_PACK = "message.shaderswitcher.no_pack";
    public static final String KEY_SAVED = "message.shaderswitcher.saved";
    public static final String KEY_BOUND = "message.shaderswitcher.bound";

    /**
     * A short action-bar label: a translation key plus its arguments, or a
     * literal name.
     */
    public record Label(boolean translatable, String text, List<Object> args) {
        public Label {
            args = List.copyOf(args);
        }

        public static Label translation(String key, Object... args) {
            return new Label(true, key, List.of(args));
        }

        public static Label literal(String text) {
            return new Label(false, text, List.of());
        }
    }

    private final IrisBridge bridge;
    private final Path storeFile;
    private final Path profilesDir;
    private ProfileStore store;

    /** Live pack whose option file the last write-back saved, or {@code null}. */
    private String lastWrittenBackPack;

    public SwitcherService(IrisBridge bridge, Path storeFile, Path profilesDir) {
        this.bridge = bridge;
        this.storeFile = storeFile;
        this.profilesDir = profilesDir;
        this.store = new ProfileStore();
    }

    public void load() throws IOException {
        store = ProfileStore.load(storeFile);
    }

    public ProfileStore store() {
        return store;
    }

    public Map<String, String> dimensionRules() {
        return store.dimensionRules();
    }

    /**
     * The profile name that appears to be applied right now: {@code "OFF"}
     * when shaders are disabled, the last applied profile recorded in the
     * store (persisted across restarts) when it still matches the live pack,
     * else the first profile using the live pack, else {@code null}.
     */
    public String currentProfileName() {
        if (!bridge.shadersEnabled()) {
            return ProfileLogic.OFF_NAME;
        }
        String pack = bridge.currentPackName();
        if (pack == null) {
            return null;
        }
        String lastApplied = store.lastAppliedProfileName();
        if (lastApplied != null && !ProfileLogic.OFF_NAME.equals(lastApplied)) {
            Optional<Profile> last = store.profileByName(lastApplied);
            if (last.isPresent() && last.get().packName().equals(pack) && last.get().enabled()) {
                return lastApplied;
            }
        }
        for (Profile profile : store.profiles()) {
            if (profile.enabled() && profile.packName().equals(pack)) {
                return profile.name();
            }
        }
        return null;
    }

    /** Next key: rotate through saved profiles plus OFF, or toggle the live pack when none are saved. */
    public Label pressNext() throws IOException {
        if (store.profiles().isEmpty()) {
            return toggleCurrent();
        }
        String next = ProfileLogic.nextInRotation(store.profileNamesInOrder(), currentProfileName());
        return applyByName(next);
    }

    /** Save key: snapshot the live pack and its option file as a new profile. */
    public Label pressSave() throws IOException {
        String name = saveCurrentPack();
        if (name == null) {
            return Label.translation(KEY_NO_PACK);
        }
        return Label.translation(KEY_SAVED, name);
    }

    /** Bind key: register the current profile (OFF included) for the given dimension. */
    public Label pressBindToDimension(String dimensionId) throws IOException {
        String current = currentProfileName();
        if (current == null) {
            // Enabled with a pack that is not a saved profile: save it first so the rule has a target.
            current = saveCurrentPack();
            if (current == null) {
                return Label.translation(KEY_NO_PACK);
            }
        }
        store.putRule(dimensionId, current);
        store.save(storeFile);
        return Label.translation(KEY_BOUND, dimensionId, current);
    }

    /** Applies a profile by name, or OFF when the name is {@code "OFF"}. */
    public Label applyByName(String name) throws IOException {
        if (ProfileLogic.OFF_NAME.equals(name)) {
            writeBackCurrentProfile();
            bridge.applyOff();
            store.setLastAppliedProfileName(ProfileLogic.OFF_NAME);
            store.save(storeFile);
            return Label.translation(KEY_OFF);
        }
        Optional<Profile> profile = store.profileByName(name);
        if (profile.isEmpty() || !packPresent(profile.get().packName())) {
            return Label.translation(KEY_NO_PACK);
        }
        writeBackCurrentProfile();
        // The write-back may have refreshed this same profile (switching to the
        // applied profile again), so read it from the store once more.
        profile = store.profileByName(name);
        if (profile.isEmpty()) {
            return Label.translation(KEY_NO_PACK);
        }
        Profile target = profile.get();
        ProfileFiles.restore(bridge.shaderpacksDirectory(), profilesDir, target,
                target.packName().equals(lastWrittenBackPack));
        bridge.apply(target.packName(), target.enabled());
        store.setLastAppliedProfileName(name);
        store.save(storeFile);
        return Label.literal(name);
    }

    /**
     * Before leaving the applied profile, snapshots the live option file back
     * into that profile so changes made on the Iris screen survive the switch.
     * A live pack without an option file was reset to every default value, so
     * the profile's snapshot is dropped and the profile becomes a
     * default-settings profile again. Switching from OFF writes nothing back:
     * there is no profile to return to.
     */
    private void writeBackCurrentProfile() throws IOException {
        lastWrittenBackPack = null;
        String current = currentProfileName();
        if (current == null || ProfileLogic.OFF_NAME.equals(current)) {
            return;
        }
        Optional<Profile> applied = store.profileByName(current);
        if (applied.isEmpty()) {
            return;
        }
        String livePack = bridge.currentPackName();
        if (livePack == null || !applied.get().packName().equals(livePack)) {
            return;
        }
        Path shaderpacks = bridge.shaderpacksDirectory();
        boolean hasOverrides = ProfileFiles.snapshot(shaderpacks, livePack, profilesDir, current);
        if (!hasOverrides) {
            ProfileFiles.discardSnapshot(profilesDir, current);
        }
        if (applied.get().hasOverrides() != hasOverrides) {
            store.addProfile(new Profile(current, applied.get().packName(), applied.get().enabled(), hasOverrides));
        }
        store.save(storeFile);
        if (hasOverrides) {
            lastWrittenBackPack = livePack;
        }
    }

    /** Saves the live pack as a new profile and returns its name, or {@code null} without a pack. */
    private String saveCurrentPack() throws IOException {
        String pack = bridge.currentPackName();
        if (pack == null || pack.isBlank()) {
            return null;
        }
        String name = ProfileLogic.uniqueName(pack, store.profileNamesInOrder());
        boolean hasOverrides = ProfileFiles.snapshot(bridge.shaderpacksDirectory(), pack, profilesDir, name);
        store.addProfile(new Profile(name, pack, true, hasOverrides));
        // The just-saved profile is the applied one now; recording it keeps a
        // following Bind from picking an older profile of the same pack.
        store.setLastAppliedProfileName(name);
        store.save(storeFile);
        return name;
    }

    /** Whether the profile's pack still exists in the shaderpacks directory. */
    private boolean packPresent(String packName) {
        Path shaderpacks = bridge.shaderpacksDirectory();
        return ProfileFiles.isValidPackName(shaderpacks, packName)
                && Files.exists(shaderpacks.resolve(packName));
    }

    private Label toggleCurrent() throws IOException {
        if (bridge.shadersEnabled()) {
            bridge.applyOff();
            store.setLastAppliedProfileName(ProfileLogic.OFF_NAME);
            store.save(storeFile);
            return Label.translation(KEY_OFF);
        }
        String pack = bridge.currentPackName();
        if (pack == null || pack.isBlank()) {
            return Label.translation(KEY_NO_PACK);
        }
        bridge.apply(pack, true);
        store.setLastAppliedProfileName(null);
        store.save(storeFile);
        return Label.literal(pack);
    }
}
